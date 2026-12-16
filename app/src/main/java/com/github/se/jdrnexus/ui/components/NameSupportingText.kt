// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.resources.C

/**
 * The `supportingText` of a field whose length is limited: [message] on the left (an error or a
 * hint, nothing by default) and, on the right, how many of [maxLength] characters [name] uses, as
 * "12/50". The field itself cuts the text to that length.
 *
 * @param counterTag test tag of the counter.
 * @param counterColor color of the counter; by default the field's supporting text color.
 */
@Composable
fun NameSupportingText(
    name: String,
    maxLength: Int,
    counterTag: String,
    counterColor: Color = Color.Unspecified,
    message: @Composable () -> Unit = {},
) {
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Box(modifier = Modifier.weight(1f)) { message() }
    Text(
        text = stringResource(R.string.character_counter, name.length, maxLength),
        color = counterColor,
        modifier = Modifier.testTag(counterTag),
    )
  }
}

/**
 * [NameSupportingText] for a field that names a file or folder: the counter goes up to
 * [JDRFile.MAX_NAME_LENGTH] and is tagged [C.Tag.file_name_counter].
 */
@Composable
fun FileNameSupportingText(name: String, message: @Composable () -> Unit = {}) {
  NameSupportingText(
      name = name,
      maxLength = JDRFile.MAX_NAME_LENGTH,
      counterTag = C.Tag.file_name_counter,
      message = message,
  )
}
