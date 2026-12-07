// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.utils

import android.net.Uri
import com.github.se.jdrnexus.model.image.ImageRepository
import com.github.se.jdrnexus.model.workspace.JDRFile
import kotlinx.coroutines.CompletableDeferred

/**
 * [ImageRepository] that records the items deleted through [deleteItemAndPictures]. Uploads, links
 * and image deletes are not used by the tests that share it and fail the test.
 *
 * @property deleteResult What [deleteItemAndPictures] returns.
 * @property deleteGate When set, [deleteItemAndPictures] waits for it before returning, so a test
 *   can observe the state while the delete runs.
 */
class FakeImageRepository(
    var deleteResult: Result<Unit> = Result.success(Unit),
    var deleteGate: CompletableDeferred<Unit>? = null,
) : ImageRepository {
  /** The id of every item [deleteItemAndPictures] received, in order. */
  val deletedItems = mutableListOf<String>()

  override suspend fun deleteItemAndPictures(fileId: String): Result<Unit> {
    deletedItems += fileId
    deleteGate?.await()
    return deleteResult
  }

  override suspend fun uploadImage(
      file: JDRFile,
      image: Uri,
      onProgress: (Float) -> Unit,
  ): Result<JDRFile> = error("Not used")

  override suspend fun getDownloadUrl(file: JDRFile): Result<String> = error("Not used")

  override suspend fun deleteImage(fileId: String): Result<Unit> = error("Not used")
}
