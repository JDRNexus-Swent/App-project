// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.resources.C

/**
 * The `supportingText` of a field that names a file or folder: [message] on the left (an error or a
 * hint, nothing by default) and, on the right, how many of [JDRFile.MAX_NAME_LENGTH] characters
 * [name] uses, as "12/50". The field itself cuts the text to that length.
 */
@Composable
fun FileNameSupportingText(name: String, message: @Composable () -> Unit = {}) {
  Row {
    Box(modifier = Modifier.weight(1f)) { message() }
    Text(
        text =
            stringResource(
                R.string.group_description_counter,
                name.length,
                JDRFile.MAX_NAME_LENGTH,
            ),
        modifier = Modifier.testTag(C.Tag.file_name_counter),
    )
  }
}
