// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.workspace.JDRFile
import com.github.se.jdrnexus.model.workspace.isContainer
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.AppTopBar
import com.github.se.jdrnexus.ui.components.FileCard
import com.github.se.jdrnexus.ui.components.FolderCard

/**
 * Searches the files of a workspace by name.
 *
 * @param onDocumentClicked opens a lore or character result.
 * @param onFolderClicked opens a folder result in its workspace; the result carries the folders
 *   above it ([DocumentSearchResult.folders]).
 * @param rootPathLabel the location shown for a result at the root of the searched workspace, such
 *   as "Personal Space" or the group's name.
 */
@Composable
fun DocumentSearchScreen(
    onBack: () -> Unit,
    onDocumentClicked: (JDRFile) -> Unit,
    onFolderClicked: (DocumentSearchResult) -> Unit,
    rootPathLabel: String,
    searchViewModel: DocumentSearchInterfaceVM = viewModel<DocumentSearchViewModel>(),
) {
  val uiState by searchViewModel.uiState.collectAsState()
  val colors = MaterialTheme.colorScheme
  val focusRequester = remember { FocusRequester() }
  val keyboardController = LocalSoftwareKeyboardController.current

  LaunchedEffect(Unit) {
    withFrameNanos {}
    focusRequester.requestFocus()
    keyboardController?.show()
  }
  BackHandler(onBack = onBack)

  Scaffold(
      containerColor = colors.background,
      topBar = {
        AppTopBar(
            title = stringResource(R.string.search_title),
            onBack = onBack,
            titleContent = {
              OutlinedTextField(
                  value = uiState.query,
                  onValueChange = searchViewModel::onQueryChanged,
                  modifier =
                      Modifier.fillMaxWidth()
                          .focusRequester(focusRequester)
                          .testTag(C.Tag.search_query),
                  placeholder = { Text(stringResource(R.string.search_hint)) },
                  leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                    )
                  },
                  trailingIcon = {
                    if (uiState.query.isNotEmpty()) {
                      IconButton(
                          onClick = searchViewModel::clearQuery,
                          modifier = Modifier.testTag(C.Tag.search_clear),
                      ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.search_clear),
                        )
                      }
                    }
                  },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                  keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
              )
            },
        )
      },
  ) { contentPadding ->
    when (val status = uiState.status) {
      DocumentSearchStatus.Blank ->
          SearchMessage(
              message = stringResource(R.string.search_blank_hint),
              modifier = Modifier.fillMaxSize().padding(contentPadding),
          )
      DocumentSearchStatus.Loading ->
          Box(
              modifier = Modifier.fillMaxSize().padding(contentPadding),
              contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(
                modifier = Modifier.testTag(C.Tag.search_loading),
                color = colors.primary,
            )
          }
      DocumentSearchStatus.NoResults ->
          SearchMessage(
              message = stringResource(R.string.search_no_results),
              modifier = Modifier.fillMaxSize().padding(contentPadding),
          )
      is DocumentSearchStatus.Error ->
          SearchMessage(
              message = stringResource(status.reason.toStringResource()),
              modifier = Modifier.fillMaxSize().padding(contentPadding),
              action = {
                TextButton(onClick = searchViewModel::retry) {
                  Text(stringResource(R.string.search_retry))
                }
              },
          )
      DocumentSearchStatus.Results ->
          LazyColumn(
              modifier = Modifier.fillMaxSize().padding(contentPadding),
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(uiState.results, key = { it.file.id }) { result ->
              // The workspace cards, without actions: the path tells same-named results apart.
              val path = result.folderPath.joinToString(" / ").ifEmpty { rootPathLabel }
              val modifier = Modifier.testTag(C.Tag.searchResult(result.file.id))
              if (result.file.isContainer()) {
                FolderCard(
                    folder = result.file,
                    onOpen = { onFolderClicked(result) },
                    modifier = modifier,
                    description = path,
                )
              } else {
                FileCard(
                    file = result.file,
                    onOpen = { onDocumentClicked(result.file) },
                    modifier = modifier,
                    description = path,
                )
              }
            }
          }
    }
  }
}

@Composable
private fun SearchMessage(
    message: String,
    modifier: Modifier = Modifier,
    action: @Composable (() -> Unit)? = null,
) {
  val colors = MaterialTheme.colorScheme
  Box(modifier = modifier.padding(24.dp), contentAlignment = Alignment.Center) {
    androidx.compose.foundation.layout.Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
          text = message,
          color = colors.onSurfaceVariant,
          style = MaterialTheme.typography.bodyLarge,
      )
      action?.invoke()
    }
  }
}

private fun SearchError.toStringResource(): Int =
    when (this) {
      SearchError.NOT_SIGNED_IN -> R.string.search_error_not_signed_in
      SearchError.GROUP_ACCESS_DENIED -> R.string.search_error_group_access_denied
      SearchError.SEARCH_FAILED -> R.string.search_error_failed
    }
