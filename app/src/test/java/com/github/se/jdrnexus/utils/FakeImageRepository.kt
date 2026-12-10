// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import android.net.Uri
import com.github.se.jdrnexus.model.image.ImageError
import com.github.se.jdrnexus.model.image.ImageException
import com.github.se.jdrnexus.model.image.ImageLink
import com.github.se.jdrnexus.model.image.ImageRepository
import com.github.se.jdrnexus.model.workspace.DocumentType
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.WorkspaceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred

/**
 * In-memory [ImageRepository] for ViewModel and screen tests. Like `ImageRepositoryFirebase`, an
 * upload fails with [ImageError.NOT_SIGNED_IN] for a file without owner and otherwise returns the
 * file as an IMAGE whose content is `images/<ownerId>/<fileId>`, created through
 * [workspaceRepository] when one is given.
 *
 * @param failure When set, every upload fails with this error after reporting its progress.
 * @param progressSteps Fractions reported to `onProgress` before the upload waits on [gate].
 * @param gate When set, an upload suspends on it after its progress, until it is completed.
 * @param workspaceRepository Where a successful upload creates its image file and where `getImage`
 *   reads it, like the real one.
 * @param downloadFailure When set, a download link request for an image fails with this error.
 * @param downloadGate When set, a download link request for an image suspends on it until
 *   completed.
 * @param linkFor The download link of an image file; [downloadUrlOf] unless a test needs a picture
 *   Coil can open without network.
 * @property deleteResult What [deleteItemAndPictures] returns.
 * @property deleteGate When set, [deleteItemAndPictures] waits for it before returning, so a test
 *   can observe the state while the delete runs.
 */
class FakeImageRepository(
    var failure: ImageError? = null,
    var progressSteps: List<Float> = emptyList(),
    var gate: CompletableDeferred<Unit>? = null,
    private val workspaceRepository: WorkspaceRepository? = null,
    var downloadFailure: ImageError? = null,
    var downloadGate: CompletableDeferred<Unit>? = null,
    private val linkFor: (JDRFile) -> String = ::downloadUrlOf,
) : ImageRepository {
  /** Every upload request, in call order: the file and the picture passed. */
  val uploads = mutableListOf<Pair<JDRFile, Uri>>()

  /** Whether an upload was cancelled while it waited on [gate]. */
  var uploadCancelled = false
    private set

  override suspend fun uploadImage(
      file: JDRFile,
      image: Uri,
      onProgress: (Float) -> Unit,
  ): Result<JDRFile> {
    uploads += file to image
    if (file.ownerId.isBlank()) return Result.failure(ImageException(ImageError.NOT_SIGNED_IN))
    progressSteps.forEach(onProgress)
    try {
      gate?.await()
    } catch (e: CancellationException) {
      uploadCancelled = true
      throw e
    }
    failure?.let {
      return Result.failure(ImageException(it))
    }
    val imageFile =
        file.copy(type = DocumentType.IMAGE, content = "images/${file.ownerId}/${file.id}")
    workspaceRepository?.createFile(imageFile)?.onFailure {
      return Result.failure(ImageException(ImageError.UNKNOWN, it))
    }
    return Result.success(imageFile)
  }

  /** Every file whose download link was asked for, in call order. */
  val downloadRequests = mutableListOf<JDRFile>()

  /**
   * Like the real repository, refuses a file that is not an image with [ImageError.NOT_AN_IMAGE];
   * otherwise waits on [downloadGate] when set, then fails with [downloadFailure] when set, else
   * returns the link [linkFor] gives the file.
   */
  override suspend fun getDownloadUrl(file: JDRFile): Result<String> {
    downloadRequests += file
    if (file.type != DocumentType.IMAGE)
        return Result.failure(ImageException(ImageError.NOT_AN_IMAGE))
    downloadGate?.await()
    downloadFailure?.let {
      return Result.failure(ImageException(it))
    }
    return Result.success(linkFor(file))
  }

  /**
   * Like the real repository, reads the file through the workspace repository given to this fake: a
   * missing file is [ImageError.NOT_FOUND], a failed read [ImageError.UNKNOWN] (the fake workspace
   * repositories fail with plain exceptions), then answers like [getDownloadUrl].
   */
  override suspend fun getImage(fileId: String): Result<ImageLink> {
    val read = checkNotNull(workspaceRepository) { "getImage reads through a workspaceRepository" }
    val file =
        read.getFile(fileId).getOrElse {
          return Result.failure(ImageException(ImageError.UNKNOWN, it))
        } ?: return Result.failure(ImageException(ImageError.NOT_FOUND))
    return getDownloadUrl(file).map { ImageLink(file.name, it) }
  }

  var deleteResult: Result<Unit> = Result.success(Unit)
  var deleteGate: CompletableDeferred<Unit>? = null

  /** The id of every item [deleteItemAndPictures] received, in order. */
  val deletedItems = mutableListOf<String>()

  override suspend fun deleteItemAndPictures(fileId: String): Result<Unit> {
    deletedItems += fileId
    deleteGate?.await()
    return deleteResult
  }
}

/** The download link [FakeImageRepository] returns for [file]. */
fun downloadUrlOf(file: JDRFile): String = "https://storage.test/${file.content}"
