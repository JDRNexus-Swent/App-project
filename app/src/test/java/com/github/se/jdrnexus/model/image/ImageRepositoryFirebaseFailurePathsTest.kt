// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.image

import android.content.ContentResolver
import android.database.MatrixCursor
import android.net.Uri
import android.provider.OpenableColumns
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.OnProgressListener
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageReference
import com.google.firebase.storage.UploadTask
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Paths the emulators cannot produce (stalled or slow uploads, failed clean-ups, offline errors),
 * with mocks as TESTING.md section 4.2 allows. The rest is tested on the emulators by
 * `ImageRepositoryFirebaseTest`.
 */
@RunWith(RobolectricTestRunner::class)
class ImageRepositoryFirebaseFailurePathsTest {

  private val image = Uri.parse("content://media/picker/0/42")
  private val file = JDRFile(id = "map", name = "Dungeon map", ownerId = "owner")
  private val stored = file.copy(type = DocumentType.IMAGE, content = "images/owner/map")
  private val picture = mockk<StorageReference>()
  private val upload = mockk<UploadTask>(relaxed = true)
  private val storage =
      mockk<FirebaseStorage> { every { reference.child("images/owner/map") } returns picture }
  private val contentResolver =
      mockk<ContentResolver> {
        every { getType(image) } returns "image/png"
        every { query(image, any(), any(), any(), any()) } returns
            MatrixCursor(arrayOf(OpenableColumns.SIZE)).apply { addRow(arrayOf(100L)) }
      }
  private val workspace = mockk<WorkspaceRepository>()
  // Unconfined, so the picture lookups run inline and the tests keep their virtual time.
  private val repository =
      ImageRepositoryFirebase(storage, contentResolver, workspace, UnconfinedTestDispatcher())

  init {
    every { picture.putFile(image, any()) } returns upload
  }

  private fun errorOf(result: Result<*>) = (result.exceptionOrNull() as? ImageException)?.error

  private fun storageFailure(httpCode: Int) =
      checkNotNull(StorageException.fromExceptionAndHttpCode(null, httpCode))

  // The error getDownloadUrl reports when Storage fails with [failure].
  private suspend fun downloadLinkErrorFor(failure: Exception): ImageError? {
    every { picture.downloadUrl } returns Tasks.forException(failure)
    return errorOf(repository.getDownloadUrl(stored))
  }

  @Test
  fun uploadReadsThePicturesTypeAndSizeOffTheCallersThread() = runTest {
    val lookupThreads = mutableListOf<String>()
    every { contentResolver.getType(image) } answers
        {
          lookupThreads += Thread.currentThread().name
          "image/png"
        }
    every { contentResolver.query(image, any(), any(), any(), any()) } answers
        {
          lookupThreads += Thread.currentThread().name
          MatrixCursor(arrayOf(OpenableColumns.SIZE)).apply { addRow(arrayOf(100L)) }
        }
    every { picture.putFile(image, any()) } throws storageFailure(403)
    every { picture.delete() } returns Tasks.forResult(null)

    val result =
        ImageRepositoryFirebase(storage, contentResolver, workspace).uploadImage(file, image) {}

    assertEquals(ImageError.PERMISSION_DENIED, errorOf(result))
    assertEquals(2, lookupThreads.size)
    assertTrue(lookupThreads.toString(), lookupThreads.none { it == Thread.currentThread().name })
    assertTrue(lookupThreads.toString(), lookupThreads.all { it.startsWith("DefaultDispatcher") })
  }

  @Test
  fun unsupportedTypeIsRefusedBeforeItsSizeIsRead() = runTest {
    every { contentResolver.getType(image) } returns "application/pdf"

    val result = repository.uploadImage(file, image)

    assertEquals(ImageError.UNSUPPORTED_FORMAT, errorOf(result))
    verify(exactly = 0) { contentResolver.query(image, any(), any(), any(), any()) }
  }

  @Test
  fun stalledUploadIsCancelledCleanedUpAndReportsNetworkAfter60Seconds() =
      runTest(timeout = 5.seconds) {
        // Offline, the SDK retries the clean-up for 2 minutes; the repository gives up after 10 s.
        val cleanup = TaskCompletionSource<Void>()
        every { picture.delete() } returns cleanup.task
        backgroundScope.launch {
          delay(120_000)
          cleanup.setResult(null)
        }

        val result = repository.uploadImage(file, image)

        assertEquals(ImageError.NETWORK, errorOf(result))
        assertEquals(70_000L, currentTime)
        verify { upload.cancel() }
        verify { picture.delete() }
      }

  @Test
  fun failedCleanupStillReturnsTheRecordError() = runTest {
    every { upload.isComplete } returns true
    every { upload.exception } returns null
    every { upload.result } returns mockk(relaxed = true)
    val refused =
        FirebaseFirestoreException("refused", FirebaseFirestoreException.Code.PERMISSION_DENIED)
    coEvery { workspace.createFile(any()) } returns Result.failure(refused)
    every { picture.delete() } returns Tasks.forException(IllegalStateException("offline"))

    val result = repository.uploadImage(file, image)

    assertEquals(ImageError.PERMISSION_DENIED, errorOf(result))
    verify { picture.delete() }
  }

  // Progress every 20 seconds restarts the 60-second countdown, so a slow upload keeps going.
  @Test
  fun progressKeepsASlowUploadRunningPast60Seconds() =
      runTest(timeout = 5.seconds) {
        val listener = slot<OnProgressListener<UploadTask.TaskSnapshot>>()
        every { upload.addOnProgressListener(capture(listener)) } returns upload
        every { picture.delete() } returns Tasks.forResult(null)
        val snapshot = mockk<UploadTask.TaskSnapshot>(relaxed = true)
        val pending = async { repository.uploadImage(file, image) }

        repeat(4) {
          advanceTimeBy(20_000)
          listener.captured.onProgress(snapshot)
        }
        runCurrent()

        assertTrue(pending.isActive)
        verify(exactly = 0) { upload.cancel() }
        pending.cancel()
      }

  @Test
  fun cancellingTheCallerStopsTheUploadAndDeletesThePicture() = runTest {
    every { picture.delete() } returns Tasks.forResult(null)
    val pending = async { repository.uploadImage(file, image) }
    runCurrent()

    pending.cancel()
    pending.join()

    verify { upload.cancel() }
    verify { picture.delete() }
  }

  @Test
  fun downloadLinkWithoutConnectionIsNetwork() = runTest {
    assertEquals(ImageError.NETWORK, downloadLinkErrorFor(storageFailure(-2)))
  }

  @Test
  fun downloadLinkServerErrorIsUnknown() = runTest {
    assertEquals(ImageError.UNKNOWN, downloadLinkErrorFor(storageFailure(500)))
  }

  @Test
  fun downloadLinkUnexpectedExceptionIsUnknown() = runTest {
    assertEquals(ImageError.UNKNOWN, downloadLinkErrorFor(IllegalStateException("unexpected")))
  }

  @Test
  fun downloadLinkWithoutAnswerIsNetworkAfter10Seconds() = runTest {
    every { picture.downloadUrl } returns TaskCompletionSource<Uri>().task

    val link = async { repository.getDownloadUrl(stored) }
    advanceTimeBy(9.seconds)
    runCurrent()
    assertTrue(link.isActive)
    advanceTimeBy(2.seconds)
    runCurrent()
    assertTrue(link.isCompleted)

    assertEquals(ImageError.NETWORK, errorOf(link.await()))
  }

  @Test
  fun imageGivesTheFileNameAndItsLink() = runTest {
    coEvery { workspace.getFile("map") } returns Result.success(stored)
    every { picture.downloadUrl } returns Tasks.forResult(Uri.parse("https://storage.test/map"))

    assertEquals(
        ImageLink(stored.name, "https://storage.test/map"),
        repository.getImage("map").getOrThrow(),
    )
  }

  // The error getImage reports when reading the image file answers [read].
  private suspend fun imageErrorForRead(read: Result<JDRFile?>): ImageError? {
    coEvery { workspace.getFile("map") } returns read
    return errorOf(repository.getImage("map"))
  }

  private fun firestoreFailure(code: FirebaseFirestoreException.Code) =
      Result.failure<JDRFile?>(FirebaseFirestoreException(code.name, code))

  @Test
  fun imageOfAMissingFileIsNotFound() = runTest {
    assertEquals(ImageError.NOT_FOUND, imageErrorForRead(Result.success(null)))
  }

  @Test
  fun imageWhoseReadIsRefusedIsPermissionDenied() = runTest {
    assertEquals(
        ImageError.PERMISSION_DENIED,
        imageErrorForRead(firestoreFailure(FirebaseFirestoreException.Code.PERMISSION_DENIED)),
    )
  }

  @Test
  fun imageReadOfflineIsNetwork() = runTest {
    assertEquals(
        ImageError.NETWORK,
        imageErrorForRead(firestoreFailure(FirebaseFirestoreException.Code.UNAVAILABLE)),
    )
  }

  @Test
  fun imageOfAFileThatIsNotAnImageIsRefused() = runTest {
    assertEquals(
        ImageError.NOT_AN_IMAGE,
        imageErrorForRead(Result.success(stored.copy(type = DocumentType.TEXT))),
    )
  }

  // ---- deleteItemAndPictures

  /**
   * deleteFile deletes the stored image, and Storage answers its picture's delete with [answer].
   */
  private fun givenImageItemWhosePictureDeleteAnswers(answer: Task<Void>) {
    coEvery { workspace.deleteFile("map", waitForServer = true) } returns
        Result.success(listOf(stored))
    every { picture.delete() } returns answer
  }

  @Test
  fun onlyThePicturesOfTheImagesDeleteFileDeletedAreDeleted() = runTest {
    val folder = JDRFile(id = "maps", ownerId = "owner", type = DocumentType.FOLDER)
    val notes = JDRFile(id = "notes", ownerId = "owner", type = DocumentType.TEXT, content = "x")
    val noPicture = stored.copy(id = "empty", content = "")
    coEvery { workspace.deleteFile("maps", waitForServer = true) } returns
        Result.success(listOf(folder, notes, stored, noPicture))
    every { picture.delete() } returns Tasks.forResult(null)

    val result = repository.deleteItemAndPictures("maps")

    assertEquals(Result.success(Unit), result)
    verify(exactly = 1) { storage.reference.child(any()) }
    verify(exactly = 1) { picture.delete() }
  }

  @Test
  fun theItemIsDeletedWaitingForTheServersAnswer() = runTest {
    givenImageItemWhosePictureDeleteAnswers(Tasks.forResult(null))

    repository.deleteItemAndPictures("map")

    // Deleting needs the server: a refusal that comes late must still be returned.
    coVerify(exactly = 1) { workspace.deleteFile("map", waitForServer = true) }
    coVerify(exactly = 0) { workspace.deleteFile("map", waitForServer = false) }
  }

  @Test
  fun refusedItemDeleteKeepsThePicturesAndReturnsItsError() = runTest {
    coEvery { workspace.deleteFile("map", waitForServer = true) } returns
        Result.failure(IllegalStateException("Too many items to delete at once (maximum 500)."))

    val result = repository.deleteItemAndPictures("map")

    assertEquals(
        "Too many items to delete at once (maximum 500).",
        result.exceptionOrNull()?.message,
    )
    verify(exactly = 0) { picture.delete() }
  }

  @Test
  fun pictureDeleteWithoutAnswerStillDeletesTheItemAfter10Seconds() =
      runTest(timeout = 5.seconds) {
        // Offline, Storage never answers: the item is gone, so the call returns after 10 s.
        givenImageItemWhosePictureDeleteAnswers(TaskCompletionSource<Void>().task)

        val result = repository.deleteItemAndPictures("map")

        assertEquals(Result.success(Unit), result)
        assertEquals(10_000L, currentTime)
        coVerify { workspace.deleteFile("map", waitForServer = true) }
      }

  @Test
  fun refusedPictureDeleteStillReportsTheDeletedItem() = runTest {
    givenImageItemWhosePictureDeleteAnswers(Tasks.forException(storageFailure(403)))

    val result = repository.deleteItemAndPictures("map")

    assertEquals(Result.success(Unit), result)
    verify { picture.delete() }
  }

  @Test
  fun missingItemDeletesNoPicture() = runTest {
    coEvery { workspace.deleteFile("map", waitForServer = true) } returns
        Result.failure(IllegalArgumentException("Item not found."))

    val result = repository.deleteItemAndPictures("map")

    assertEquals("Item not found.", result.exceptionOrNull()?.message)
    verify(exactly = 0) { picture.delete() }
  }
}
