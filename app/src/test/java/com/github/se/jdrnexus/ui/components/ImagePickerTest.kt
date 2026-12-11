// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import android.app.Activity
import android.content.ContentResolver
import android.content.Intent
import android.database.MatrixCursor
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.jdrnexus.utils.RecordingPickerOwner
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Tests of [rememberImagePicker] and [pickedImageName]. */
@RunWith(AndroidJUnit4::class)
class ImagePickerTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val picture = Uri.parse("content://media/picker/0/42")
  private val picker = RecordingPickerOwner()

  @Test
  fun pickerAsksForImagesOnlyAndPassesThePickedPicture() {
    val picked = showPicker()

    composeTestRule.onNodeWithTag(PICK).performClick()
    answerPicker(Activity.RESULT_OK, Intent().setData(picture))

    assertEquals(
        PickVisualMedia.ImageOnly,
        (picker.inputs.single() as PickVisualMediaRequest).mediaType,
    )
    assertEquals(listOf(picture), picked)
  }

  @Test
  fun closingThePickerWithoutAPictureCallsNothing() {
    val picked = showPicker()

    composeTestRule.onNodeWithTag(PICK).performClick()
    answerPicker(Activity.RESULT_CANCELED, null)

    assertEquals(1, picker.requestCodes.size)
    assertEquals(emptyList<Uri>(), picked)
  }

  @Test
  fun nameDropsTheImageExtension() {
    assertEquals("map", pickedImageName(resolverNaming("map.png"), picture, FALLBACK))
    assertEquals("old.map", pickedImageName(resolverNaming("old.map.webp"), picture, FALLBACK))
    assertEquals("Harbour", pickedImageName(resolverNaming(" Harbour .jpg"), picture, FALLBACK))
    assertEquals("Dr. Dre", pickedImageName(resolverNaming("Dr. Dre.JPEG"), picture, FALLBACK))
  }

  @Test
  fun nameWithoutImageExtensionIsKept() {
    assertEquals("map", pickedImageName(resolverNaming("map"), picture, FALLBACK))
    assertEquals("Dr. Dre", pickedImageName(resolverNaming("Dr. Dre"), picture, FALLBACK))
    assertEquals("Dr.Pepper", pickedImageName(resolverNaming("Dr.Pepper"), picture, FALLBACK))
  }

  @Test
  fun blankOrMissingNameGivesTheFallback() {
    assertEquals(FALLBACK, pickedImageName(resolverNaming(".png"), picture, FALLBACK))
    assertEquals(FALLBACK, pickedImageName(resolverNaming(null), picture, FALLBACK))
    assertEquals(FALLBACK, pickedImageName(resolverWithRows(), picture, FALLBACK))
    assertEquals(FALLBACK, pickedImageName(resolverReturning(null), picture, FALLBACK))
  }

  @Test
  fun aPhotoPickerIdInsteadOfANameGivesTheFallback() {
    // The Android photo picker names a picture by its media id, not by its file name.
    assertEquals(FALLBACK, pickedImageName(resolverNaming("1000012345.jpg"), picture, FALLBACK))
    assertEquals(FALLBACK, pickedImageName(resolverNaming("42"), picture, FALLBACK))
    assertEquals("Map 2", pickedImageName(resolverNaming("Map 2.png"), picture, FALLBACK))
  }

  @Test
  fun refusedQueryGivesTheFallback() {
    val resolver = mockk<ContentResolver>()
    every { resolver.query(picture, any(), null, null, null) } throws SecurityException("denied")

    assertEquals(FALLBACK, pickedImageName(resolver, picture, FALLBACK))
  }

  private fun showPicker(): List<Uri> {
    val picked = mutableListOf<Uri>()
    composeTestRule.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
        val pick = rememberImagePicker { picked += it }
        Button(onClick = pick, modifier = Modifier.testTag(PICK)) { Text("Pick") }
      }
    }
    return picked
  }

  private fun answerPicker(resultCode: Int, data: Intent?) {
    composeTestRule.runOnIdle {
      picker.activityResultRegistry.dispatchResult(
          picker.requestCodes.single(),
          resultCode,
          data,
      )
    }
    composeTestRule.waitForIdle()
  }

  private fun resolverNaming(name: String?) = resolverWithRows(arrayOf(name))

  private fun resolverWithRows(vararg rows: Array<Any?>) =
      resolverReturning(
          MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { rows.forEach(::addRow) }
      )

  private fun resolverReturning(cursor: MatrixCursor?): ContentResolver {
    val resolver = mockk<ContentResolver>()
    every { resolver.query(picture, any(), null, null, null) } returns cursor
    return resolver
  }

  private companion object {
    const val PICK = "pick"
    const val FALLBACK = "Image"
  }
}
