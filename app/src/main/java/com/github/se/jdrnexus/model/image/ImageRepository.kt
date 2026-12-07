// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.model.image

import android.net.Uri
import com.github.se.jdrnexus.model.workspace.JDRFile

/**
 * Stores the pictures of image files: the picture in Firebase Storage at
 * `images/<ownerId>/<fileId>`, and a [JDRFile] of type IMAGE whose `content` is that path
 * (DATA_ARCHITECTURE.md, section 1.9). Failures are a [Result.failure] holding an [ImageException];
 * cancellation is rethrown.
 */
interface ImageRepository {

  /**
   * Uploads the picture at [image] (a JPEG, PNG or WebP of at most 10 MiB) and creates its image
   * file from [file]. Fails with [ImageError.NETWORK] after 60 seconds without progress. When the
   * upload stalls or is cancelled, or the file cannot be created, the uploaded picture is deleted
   * again; if that delete gets no answer within 10 seconds, the picture stays in Storage, readable
   * only by its owner. When Storage refuses the upload (for example a second upload with the same
   * file id, since a picture is never overwritten), nothing is deleted.
   *
   * @param onProgress receives the fraction uploaded, from 0 to 1.
   */
  suspend fun uploadImage(
      file: JDRFile,
      image: Uri,
      onProgress: (Float) -> Unit = {},
  ): Result<JDRFile>

  /** Returns a download link to the picture of [file], for its owner and its groups' members. */
  suspend fun getDownloadUrl(file: JDRFile): Result<String>

  /**
   * Deletes the picture of the image file [fileId], then its record. Use it instead of
   * `WorkspaceRepository.deleteFile`, which would leave the picture in Storage.
   */
  suspend fun deleteImage(fileId: String): Result<Unit>

  /**
   * Deletes the item [fileId] of any type with `WorkspaceRepository.deleteFile`: a folder with its
   * content in its owner's personal space, leaving every group it is in, while the items of other
   * members stay in the groups. Then deletes the pictures of the image files it deleted, so none is
   * left in Storage.
   *
   * The records go first, so no record ever points to a missing picture. Unlike the other
   * operations, a failure is the one `WorkspaceRepository.deleteFile` returns (for example "Too
   * many items to delete at once"), and then nothing is deleted. A picture that cannot be deleted
   * within 10 seconds (offline, or refused) is logged and stays in Storage, where only its owner
   * can read it: the call still succeeds, since the item is gone.
   */
  suspend fun deleteItemAndPictures(fileId: String): Result<Unit>
}

/** Why an image operation failed. */
enum class ImageError {
  NOT_SIGNED_IN,
  TOO_LARGE,
  UNSUPPORTED_FORMAT,
  NOT_AN_IMAGE,
  NOT_FOUND,
  PERMISSION_DENIED,
  NETWORK,
  UNKNOWN,
}

/** Failure of an [ImageRepository] operation. */
class ImageException(val error: ImageError, cause: Throwable? = null) : Exception(error.name, cause)
