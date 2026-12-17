// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: OpenAI Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.ui.profile

// Co-authored-by: Codex <codex@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.se.jdrnexus.R
import com.github.se.jdrnexus.model.profile.ProfileStats
import com.github.se.jdrnexus.model.profile.UserProfile.Companion.USERNAME_MAX_LENGTH
import com.github.se.jdrnexus.model.profile.UserProfile.Companion.USERNAME_MIN_LENGTH
import com.github.se.jdrnexus.resources.C
import com.github.se.jdrnexus.ui.components.AppTopBar
import com.github.se.jdrnexus.ui.components.NeedsConnectionHint
import com.github.se.jdrnexus.ui.components.ScreenBottomBar
import com.github.se.jdrnexus.ui.components.rememberImagePicker
import com.github.se.jdrnexus.ui.theme.LocalAppUiColors

/**
 * Displays the signed-in user's profile and forwards edits to the supplied ViewModel.
 *
 * System back cancels the edit form when no save is running. Leaving the screen (back button,
 * system back, or a bottom-bar tab) while [ProfileUiState.isSaving] is true first asks the user to
 * confirm, since leaving cancels the save or picture upload. The dialog closes by itself when the
 * save ends.
 *
 * Editing the profile needs the server: offline, Edit profile is disabled and a "Needs a
 * connection" line under it explains why, in place of the error the failed load would show. If the
 * connection drops while the edit form is open, Save and the picture picker are disabled with the
 * same line under the form, and the drafts can still be typed.
 */
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModelInterface,
    onBack: () -> Unit,
    onTabSelected: (String) -> Unit,
    selectedTab: String = "Home",
) {
  val state by viewModel.uiState.collectAsState()
  val isOnline by viewModel.isOnline.collectAsState()
  val pickPicture = rememberImagePicker(viewModel::updateProfilePicture)
  LaunchedEffect(viewModel) { viewModel.loadProfile() }
  // The exit waiting for confirmation: BACK_EXIT or the name of a tab. Saveable so the dialog
  // survives a rotation.
  var pendingExit by rememberSaveable { mutableStateOf<String?>(null) }
  val leave = { exit: String -> if (exit == BACK_EXIT) onBack() else onTabSelected(exit) }
  val requestExit = { exit: String -> if (state.isSaving) pendingExit = exit else leave(exit) }
  LaunchedEffect(state.isSaving) { if (!state.isSaving) pendingExit = null }
  // A running save comes first: the editor's Cancel button is disabled meanwhile, so system back
  // asks to leave instead of cancelling the edit.
  BackHandler {
    if (state.isEditing && !state.isSaving) viewModel.cancelEditing() else requestExit(BACK_EXIT)
  }

  pendingExit?.let { exit ->
    LeaveWhileSavingDialog(
        onLeave = {
          pendingExit = null
          leave(exit)
        },
        onStay = { pendingExit = null },
    )
  }

  ProfileContent(
      state,
      isOnline = isOnline,
      onRetry = viewModel::loadProfile,
      onStartEditing = viewModel::startEditing,
      onUsernameChange = viewModel::onUsernameChange,
      onBioChange = viewModel::onBioChange,
      onCancel = viewModel::cancelEditing,
      onSave = viewModel::saveProfile,
      onBack = { requestExit(BACK_EXIT) },
      onTabSelected = requestExit,
      selectedTab = selectedTab,
      onPickPicture = pickPicture,
  )
}

/** [ProfileScreen]'s pending exit for the back button, as opposed to a tab name. */
private const val BACK_EXIT = "back"

/** Asks whether to leave the profile while a save or picture upload is still running. */
@Composable
private fun LeaveWhileSavingDialog(onLeave: () -> Unit, onStay: () -> Unit) {
  AlertDialog(
      modifier = Modifier.testTag(C.Tag.profile_leave_dialog),
      onDismissRequest = onStay,
      title = { Text(stringResource(R.string.profile_leave_title)) },
      text = { Text(stringResource(R.string.profile_leave_message)) },
      confirmButton = {
        TextButton(onClick = onLeave, modifier = Modifier.testTag(C.Tag.profile_leave_confirm)) {
          Text(stringResource(R.string.profile_leave_confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = onStay, modifier = Modifier.testTag(C.Tag.profile_leave_stay)) {
          Text(stringResource(R.string.profile_leave_stay))
        }
      },
  )
}

@Composable
private fun ProfileContent(
    state: ProfileUiState,
    isOnline: Boolean,
    onRetry: () -> Unit,
    onStartEditing: () -> Unit,
    onUsernameChange: (String) -> Unit,
    onBioChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    onTabSelected: (String) -> Unit,
    selectedTab: String,
    onPickPicture: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Scaffold(
      containerColor = colors.background,
      contentColor = colors.onBackground,
      topBar = { AppTopBar(title = stringResource(R.string.profile_title), onBack = onBack) },
      bottomBar = { ScreenBottomBar(selectedTab, onTabSelected) },
  ) { padding ->
    Column(
        modifier =
            Modifier.fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      val profile = state.profile
      val profileLoaded = profile.userId.isNotBlank()
      if (state.isLoading) {
        CircularProgressIndicator(Modifier.testTag(C.Tag.profile_loading))
      } else {
        // Offline, any error comes from the missing connection (the load needs the server): the
        // "Needs a connection" line says so instead of Firestore's raw message. Back online, a save
        // stopped by the lost connection has to be made again: the error says so.
        state.errorMessage
            ?.takeIf { isOnline }
            ?.let { error ->
              Text(
                  error.text(),
                  Modifier.testTag(C.Tag.profile_error),
                  color = colors.error,
              )
              if (!profileLoaded && !state.isEditing) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag(C.Tag.profile_retry),
                ) {
                  Text(stringResource(R.string.common_retry))
                }
              }
            }
        if (state.isSaving) {
          LinearProgressIndicator(Modifier.fillMaxWidth().testTag(C.Tag.profile_saving))
        }
        ProfilePicture(
            pictureUrl = profile.pictureUrl,
            isEditable = state.isEditing,
            onPickPicture = onPickPicture,
            enabled = isOnline && !state.isSaving,
        )
        if (state.isEditing) {
          ProfileEditor(state, isOnline, onUsernameChange, onBioChange, onCancel, onSave)
        } else {
          Text(
              profile.username.ifBlank { stringResource(R.string.profile_no_username) },
              Modifier.testTag(C.Tag.profile_username),
              style = MaterialTheme.typography.headlineMedium,
              textAlign = TextAlign.Center,
          )
          Text(
              profile.bio.ifBlank { stringResource(R.string.profile_no_description) },
              Modifier.testTag(C.Tag.profile_bio),
              color = colors.onSurfaceVariant,
              textAlign = TextAlign.Center,
          )
          ProfileStatistics(state.stats)
          val canEdit = isOnline && !state.isSaving
          OutlinedButton(
              onClick = onStartEditing,
              modifier = Modifier.fillMaxWidth().testTag(C.Tag.profile_edit),
              enabled = canEdit,
              border = BorderStroke(1.dp, if (canEdit) colors.primary else colors.outline),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
          ) {
            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.profile_edit))
          }
          NeedsConnectionHint(isOnline = isOnline, tag = C.Tag.profile_needs_connection)
        }
      }
    }
  }
}

@Composable
private fun ProfileEditor(
    state: ProfileUiState,
    isOnline: Boolean,
    onUsernameChange: (String) -> Unit,
    onBioChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
  ProfileTextField(
      label = stringResource(R.string.auth_username_label),
      hint = stringResource(R.string.profile_username_hint),
      tag = C.Tag.profile_username,
      value = state.usernameDraft,
      onValueChange = onUsernameChange,
      enabled = !state.isSaving,
      error = state.usernameError?.text(),
  )
  ProfileTextField(
      label = stringResource(R.string.profile_description_label),
      hint = stringResource(R.string.profile_description_hint),
      tag = C.Tag.profile_bio,
      value = state.bioDraft,
      onValueChange = onBioChange,
      enabled = !state.isSaving,
      error = state.bioError?.text(),
      minLines = 3,
      capitalization = KeyboardCapitalization.Sentences,
  )
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
    TextButton(
        onClick = onCancel,
        modifier = Modifier.testTag(C.Tag.profile_cancel),
        enabled = !state.isSaving,
    ) {
      Text(stringResource(R.string.common_cancel))
    }
    Button(
        onClick = onSave,
        modifier = Modifier.testTag(C.Tag.profile_save),
        enabled = isOnline && state.canSave && !state.isSaving,
    ) {
      Text(stringResource(R.string.common_save))
    }
  }
  NeedsConnectionHint(isOnline = isOnline, tag = C.Tag.profile_needs_connection)
}

@Composable
private fun ProfileTextField(
    label: String,
    hint: String,
    tag: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    error: String?,
    minLines: Int = 1,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
) {
  OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      modifier = Modifier.fillMaxWidth().testTag(tag),
      enabled = enabled,
      label = { Text(label) },
      placeholder = { Text(hint) },
      isError = error != null,
      supportingText = error?.let { message -> { Text(message) } },
      keyboardOptions = KeyboardOptions(capitalization = capitalization),
      singleLine = minLines == 1,
      minLines = minLines,
  )
}

@Composable
private fun ProfileStatistics(stats: ProfileStats) {
  val colors = MaterialTheme.colorScheme
  val counters =
      listOf(
          stringResource(R.string.profile_stat_campaigns) to stats.campaignsCreated,
          stringResource(R.string.profile_stat_groups) to stats.groupsJoined,
          stringResource(R.string.profile_stat_files) to stats.filesCreated,
      )
  Row(
      Modifier.fillMaxWidth().height(IntrinsicSize.Min).testTag(C.Tag.profile_stats),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    counters.forEach { (label, value) ->
      Surface(
          modifier = Modifier.weight(1f).fillMaxHeight(),
          shape = MaterialTheme.shapes.medium,
          color = colors.surface,
          contentColor = colors.onSurface,
          border = BorderStroke(1.dp, colors.outline),
      ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(value.toString(), style = MaterialTheme.typography.headlineSmall)
          Text(
              label,
              color = colors.onSurfaceVariant,
              style = MaterialTheme.typography.labelSmall,
              textAlign = TextAlign.Center,
          )
        }
      }
    }
  }
}

@Composable
private fun ProfilePicture(
    pictureUrl: String,
    isEditable: Boolean,
    onPickPicture: () -> Unit,
    enabled: Boolean,
) {
  val colors = MaterialTheme.colorScheme
  val pickerModifier =
      if (!isEditable) {
        Modifier
      } else {
        Modifier.testTag(C.Tag.profile_pick_picture)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = stringResource(R.string.profile_change_picture),
                onClick = onPickPicture,
            )
      }
  Box(
      Modifier.size(100.dp)
          .clip(CircleShape)
          .background(colors.surface)
          .border(1.dp, colors.outline, CircleShape)
          .then(pickerModifier),
  ) {
    val imageModifier = Modifier.fillMaxSize().testTag(C.Tag.profile_picture)
    if (pictureUrl.isBlank()) {
      val logo =
          if (LocalAppUiColors.current.isDarkTheme) R.drawable.app_logo_dark
          else R.drawable.app_logo_light
      Image(
          painterResource(logo),
          stringResource(R.string.profile_default_picture),
          imageModifier,
          contentScale = ContentScale.Crop,
      )
    } else {
      AsyncImage(
          model = pictureUrl,
          contentDescription = stringResource(R.string.profile_picture),
          modifier = imageModifier,
          placeholder = painterResource(R.drawable.profile_picture_loading),
          error = painterResource(R.drawable.profile_picture_error),
          contentScale = ContentScale.Crop,
      )
    }
    if (isEditable) {
      Icon(
          Icons.Default.Edit,
          contentDescription = null,
          modifier =
              Modifier.align(Alignment.BottomEnd)
                  .padding(10.dp)
                  .background(colors.surface, CircleShape)
                  .padding(5.dp)
                  .size(16.dp),
          tint = colors.primary,
      )
    }
  }
}

// @Preview(name = "Light", showBackground = true)
// @Preview(
//    name = "Dark",
//    showBackground = true,
//    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES,
// )
// @Composable
// private fun ProfileScreenPreview() {
//  ProfilePreview(PreviewProfileViewModel.previewState)
// }
//
// @Preview(name = "Editing", showBackground = true)
// @Preview(
//    name = "Dark Editing",
//    showBackground = true,
//    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES,
// )
// @Composable
// private fun EditingProfileScreenPreview() {
//  ProfilePreview(
//      PreviewProfileViewModel.previewState.copy(
//          isEditing = true,
//          usernameDraft = "Mira Chen",
//      )
//  )
// }
//
// @Composable
// private fun ProfilePreview(state: ProfileUiState) {
//  SampleAppTheme {
//    ProfileContent(
//        state = state,
//        viewModel = PreviewProfileViewModel,
//        onBack = {},
//        onTabSelected = {},
//        selectedTab = "Home",
//        onPickPicture = {},
//    )
//  }
// }
//
// private object PreviewProfileViewModel : ProfileViewModelInterface {
//  val previewState =
//      ProfileUiState(
//          profile = UserProfile(username = "Mira Chen", bio = "Game master of the Lantern
// Below."),
//          stats = ProfileStats(campaignsCreated = 4, groupsJoined = 6, filesCreated = 23),
//          isLoading = false,
//      )
//  override val uiState = MutableStateFlow(previewState)
//
//  override fun loadProfile() = Unit
//
//  override fun startEditing() = Unit
//
//  override fun onUsernameChange(username: String) = Unit
//
//  override fun onBioChange(bio: String) = Unit
//
//  override fun cancelEditing() = Unit
//
//  override fun saveProfile() = Unit
//
//  override fun updateProfilePicture(image: Uri) = Unit
// }

@Composable
internal fun ProfileError.text(): String =
    when (this) {
      ProfileError.USERNAME_REQUIRED -> stringResource(R.string.profile_error_username_required)
      ProfileError.USERNAME_TOO_SHORT ->
          pluralStringResource(
              R.plurals.profile_error_username_too_short,
              USERNAME_MIN_LENGTH,
              USERNAME_MIN_LENGTH,
          )
      ProfileError.USERNAME_TOO_LONG ->
          pluralStringResource(
              R.plurals.profile_error_username_too_long,
              USERNAME_MAX_LENGTH,
              USERNAME_MAX_LENGTH,
          )
      ProfileError.BIO_TOO_LONG ->
          pluralStringResource(R.plurals.profile_error_bio_too_long, BIO_MAX_LENGTH, BIO_MAX_LENGTH)
      ProfileError.ACCOUNT_CHANGED -> stringResource(R.string.profile_error_account_changed)
      ProfileError.SIGNED_OUT -> stringResource(R.string.profile_error_signed_out)
      ProfileError.LOAD_FAILED -> stringResource(R.string.profile_error_load_failed)
      ProfileError.SAVE_FAILED -> stringResource(R.string.profile_error_save_failed)
      ProfileError.PICTURE_FAILED -> stringResource(R.string.profile_error_picture_failed)
      ProfileError.PROFILE_REQUIRED -> stringResource(R.string.profile_error_profile_required)
      ProfileError.OFFLINE -> stringResource(R.string.connection_lost)
    }
