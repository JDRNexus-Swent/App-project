// Co-authored-by: Codex <noreply@openai.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.github.se.jdrnexus.resources

// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Codex <codex@openai.com>

// Like R, but C
/**
 * Contains test tags used to identify UI elements in Jetpack Compose.
 *
 * These constants provide stable, reusable identifiers for elements such as text fields, buttons,
 * and containers. They allow UI tests to locate and interact with specific components using
 * `Modifier.testTag()` and `onNodeWithTag()`, without depending on the element's displayed text or
 * position in the UI.
 *
 * Keeping tags centralized avoids hard-coded strings throughout the application and helps ensure
 * that the UI implementation and its tests use the same identifiers.
 */
object C {
  object Tag {
    const val game_player_back = "game_player_back"
    const val game_player_list = "game_player_list"
    const val game_player_title = "game_player_title"
    const val game_player_current_hp = "game_player_current_hp"
    const val game_player_hp_progress = "game_player_hp_progress"
    const val game_player_hp_decrease = "game_player_hp_decrease"
    const val game_player_hp_increase = "game_player_hp_increase"
    const val game_player_save = "game_player_save"
    const val game_player_save_success = "game_player_save_success"
    const val game_player_leave_error = "game_player_leave_error"
    const val game_player_leave_anyway = "game_player_leave_anyway"
    const val game_player_stay = "game_player_stay"
    const val game_player_loading = "game_player_loading"
    const val game_player_empty = "game_player_empty"
    const val game_player_error = "game_player_error"
    const val game_player_character_name = "game_player_character_name"
    const val game_player_saving = "game_player_saving"
    const val game_player_workspace = "game_player_workspace"
    const val game_player_turn_banner = "game_player_turn_banner"
    const val game_activity_feed = "game_activity_feed"
    const val game_activity_loading = "game_activity_loading"
    const val game_activity_empty = "game_activity_empty"
    const val game_activity_error = "game_activity_error"

    fun gamePlayerStatRoll(statId: String) = "game_player_stat_roll_$statId"

    const val edit_character_list = "edit_character_list"
    const val edit_character_back = "edit_character_back"
    const val edit_character_name = "edit_character_name"
    const val edit_character_current_hp = "edit_character_current_hp"
    const val edit_character_max_hp = "edit_character_max_hp"
    const val edit_character_stats = "edit_character_stats"
    const val edit_character_add_stat = "edit_character_add_stat"
    const val edit_character_actions = "edit_character_actions"
    const val edit_character_add_action = "edit_character_add_action"
    const val edit_character_error = "edit_character_error"
    const val edit_character_save = "edit_character_save"
    const val edit_file_discard_dialog = "edit_file_discard_dialog"
    const val edit_file_discard_confirm = "edit_file_discard_confirm"
    const val edit_file_discard_cancel = "edit_file_discard_cancel"

    /** Tag of the remove button of the lore section with [sectionId]. */
    fun editLoreRemoveSection(sectionId: String) = "remove_section_$sectionId"

    /** Tag of the name field of the character stat with [statId]. */
    fun editCharacterStatName(statId: String) = "stat_name_$statId"

    /** Tag of the value field of the character stat with [statId]. */
    fun editCharacterStatValue(statId: String) = "stat_value_$statId"

    /** Tag of the remove button of the character stat with [statId]. */
    fun editCharacterRemoveStat(statId: String) = "remove_stat_$statId"

    /** Tag of the name field of the character action with [actionId]. */
    fun editCharacterActionName(actionId: String) = "action_name_$actionId"

    /** Tag of the description field of the character action with [actionId]. */
    fun editCharacterActionDescription(actionId: String) = "action_description_$actionId"

    /** Tag of the remove button of the character action with [actionId]. */
    fun editCharacterRemoveAction(actionId: String) = "remove_action_$actionId"

    const val edit_lore_list = "edit_lore_list"
    const val edit_lore_back = "edit_lore_back"
    const val edit_lore_title = "edit_lore_title"
    const val edit_lore_sections = "edit_lore_sections"
    const val edit_lore_new_section_title = "add_section_title"
    const val edit_lore_new_section_description = "add_section_description"
    const val edit_lore_confirm_add_section = "confirm_add_section"
    const val edit_lore_error = "edit_lore_error"
    const val edit_lore_save = "edit_lore_save"

    /** Tag of the title field of the lore section with [sectionId]. */
    fun editLoreSectionTitle(sectionId: String) = "section_title_$sectionId"

    /** Tag of the description field of the lore section with [sectionId]. */
    fun editLoreSectionDescription(sectionId: String) = "section_description_$sectionId"

    fun gamePlayerNavigationTab(name: String) = "game_player_navigation_$name"

    const val main_screen_container = "main_screen_container"
    const val session_loading = "session_loading"

    const val shared_top_bar = "shared_top_bar"
    const val shared_back_button = "shared_back_button"
    const val shared_bottom_bar = "shared_bottom_bar"
    const val offline_banner = "offline_banner"
    const val needs_connection = "needs_connection"
    const val game_management_create_group = "game_management_create_group"
    const val game_management_create_group_dialog = "game_management_create_group_dialog"
    const val game_management_group_name = "game_management_group_name"
    const val game_management_create_group_confirm = "game_management_create_group_confirm"
    const val create_group_needs_connection = "create_group_needs_connection"
    const val create_group_description = "create_group_description"
    const val create_group_name_counter = "create_group_name_counter"
    const val file_name_counter = "file_name_counter"
    const val join_needs_connection = "join_needs_connection"
    const val invite_needs_connection = "invite_needs_connection"
    const val workspace_dialog_needs_connection = "workspace_dialog_needs_connection"
    const val sign_out_unsynced_dialog = "sign_out_unsynced_dialog"
    const val sign_out_unsynced_cancel = "sign_out_unsynced_cancel"
    const val sign_out_unsynced_confirm = "sign_out_unsynced_confirm"
    const val personal_space_new_character = "personal_space_new_character"
    const val personal_space_new_lore = "personal_space_new_lore"
    const val personal_space_delete_dialog = "personal_space_delete_dialog"
    const val personal_space_delete_message = "personal_space_delete_message"
    const val personal_space_delete_confirm = "personal_space_delete_confirm"
    const val personal_space_delete_progress = "personal_space_delete_progress"
    const val personal_space_delete_cancel = "personal_space_delete_cancel"
    const val personal_space_delete_needs_connection = "personal_space_delete_needs_connection"
    const val sort_order_button = "sort_order_button"

    fun sortOrderOption(order: String) = "sort_order_option_$order"

    const val search_open = "document_search_open"
    const val search_query = "document_search_query"
    const val search_clear = "document_search_clear"
    const val search_loading = "document_search_loading"

    const val profile_picture = "profile_picture"
    const val profile_username = "profile_username"
    const val profile_bio = "profile_bio"
    const val profile_stats = "profile_stats"
    const val profile_edit = "profile_edit"
    const val profile_save = "profile_save"
    const val profile_cancel = "profile_cancel"
    const val profile_pick_picture = "profile_pick_picture"
    const val personal_new_image = "personal_new_image"
    const val image_upload_progress = "image_upload_progress"
    const val image_leave_dialog = "image_leave_dialog"
    const val image_leave_confirm = "image_leave_confirm"
    const val image_leave_stay = "image_leave_stay"
    const val image_name_dialog = "image_name_dialog"
    const val image_name_close = "image_name_close"
    const val image_name_input = "image_name_input"
    const val image_name_upload = "image_name_upload"
    const val image_name_cancel = "image_name_cancel"
    const val image_name_needs_connection = "image_name_needs_connection"
    const val image_viewer_loading = "image_viewer_loading"
    const val image_viewer_picture = "image_viewer_picture"
    const val image_viewer_error = "image_viewer_error"
    const val image_viewer_retry = "image_viewer_retry"
    const val profile_retry = "profile_retry"
    const val profile_loading = "profile_loading"
    const val profile_saving = "profile_saving"
    const val profile_error = "profile_error"
    const val profile_needs_connection = "profile_needs_connection"
    /** Dialog asking to confirm leaving the profile while a save or picture upload runs. */
    const val profile_leave_dialog = "profile_leave_dialog"
    const val profile_leave_confirm = "profile_leave_confirm"
    const val profile_leave_stay = "profile_leave_stay"
    /** Button opening the profile screen, in the top bar of Home and of Campaigns. */
    const val open_profile = "open_profile"
    /** The user's picture inside the profile button, shown when they have one. */
    const val open_profile_picture = "open_profile_picture"

    const val home_title = "home_title"
    const val home_logout = "home_logout"
    const val home_soundboard_button = "home_to_soundboard"
    const val home_dice_button = "home_to_dice"

    /** The bar holding the Dice and Soundboard buttons. */
    const val home_tool_bar = "home_tool_bar"

    /** Header of Home's Upcoming sessions section, drawn by the layout. */
    const val home_section_upcoming = "home_section_upcoming"

    /** Header of Home's Near you section, drawn by the layout. */
    const val home_section_near_you = "home_section_near_you"

    /** Header of Home's Recent groups section, drawn by the layout. */
    const val home_section_recent = "home_section_recent"

    /** Placeholder Home's Recent groups section shows while the groups load. */
    const val recent_groups_loading = "recent_groups_loading"

    /** Row of the group [groupId] in Home's Recent groups section. */
    fun recentGroupRow(groupId: String) = "recent_group_row_$groupId"

    /** "Manage" button of the group [groupId] in Home's Recent groups section. */
    fun recentGroupManage(groupId: String) = "recent_group_manage_$groupId"

    /** Border that marks the card of the group [groupId] on Campaigns after Home opened it. */
    fun groupFocusBorder(groupId: String) = "group_focus_border_$groupId"

    /** Card Home shows instead of Upcoming and Recent when the user has no group. */
    const val home_no_group = "home_no_group"

    /** Button of the no-group card; opens Campaigns. */
    const val home_no_group_button = "home_no_group_button"

    /** Card Home shows instead of Upcoming and Recent when the groups failed to load. */
    const val home_groups_error = "home_groups_error"

    /** Retry button of the group-load error card. */
    const val home_groups_retry = "home_groups_retry"

    /** Placeholder Home's Upcoming sessions section shows while it loads. */
    const val home_upcoming_loading = "home_upcoming_loading"

    /** Slim card Home's Upcoming sessions section shows when no session is planned. */
    const val home_upcoming_empty = "home_upcoming_empty"

    /** Upcoming Sessions could not load its data. */
    const val home_upcoming_error = "home_upcoming_error"

    /** The swipeable row of Upcoming sessions cards. */
    const val home_upcoming_pager = "home_upcoming_pager"

    /** Tag of the Upcoming sessions card at [index] (0 for the soonest session). */
    fun homeUpcomingCard(index: Int) = "home_upcoming_card_$index"

    /** Default picture of an Upcoming sessions card. */
    const val home_upcoming_image = "home_upcoming_image"

    /** The group's cover on an Upcoming sessions card, drawn over its default picture. */
    const val home_upcoming_cover = "home_upcoming_cover"

    /** Placeholder of Home's Near you section while it loads. */
    const val near_you_loading = "near_you_loading"

    /** Text of Near you when no open adventure is within 10 km. */
    const val near_you_empty = "near_you_empty"

    /** Text of Near you when the location permission is not granted. */
    const val near_you_location_off = "near_you_location_off"

    /** "See more" chip under Near you, shown in every state, that opens the Map. */
    const val near_you_open_map = "near_you_open_map"

    /** Text of Near you when there is no connection. */
    const val near_you_offline = "near_you_offline"

    /** Text of Near you when the location or the adventures could not be loaded. */
    const val near_you_error = "near_you_error"

    /** Retry button of Near you's error state. */
    const val near_you_retry = "near_you_retry"

    /** The row of the adventure with the given [id] in Near you. */
    fun nearYouAdventure(id: String) = "near_you_adventure_$id"

    /** The scrolling column holding the whole sign-in form. */
    const val sign_in_scroll_container = "sign_in_scroll_container"
    const val sign_in_email = "auth_sign_in_email"
    const val sign_in_password = "auth_sign_in_password"
    const val sign_in_password_visibility = "auth_sign_in_password_visibility"
    const val sign_in_submit = "auth_sign_in_submit"
    const val sign_in_google = "auth_sign_in_google"
    const val sign_in_sign_up = "auth_sign_in_sign_up"
    const val sign_up_username = "auth_sign_up_username"
    const val sign_up_email = "auth_sign_up_email"
    const val sign_up_password = "auth_sign_up_password"
    const val sign_up_password_visibility = "auth_sign_up_password_visibility"
    const val sign_up_submit = "auth_sign_up_submit"
    const val sign_up_sign_in = "auth_sign_up_sign_in"
    const val sign_up_scroll_container = "sign_up_scroll_container"

    fun bottomTab(name: String) = "bottom_tab_$name"

    const val map_screen = "map_screen"
    const val map_google_map = "map_google_map"
    const val map_game_pin = "map_game_pin"
    const val map_own_game_pin = "map_own_game_pin"
    const val map_city_search_field = "map_city_search_field"
    const val map_city_search_button = "map_city_search_button"
    const val map_filters_toggle = "map_filters_toggle"
    const val map_available_seats_filter = "map_available_seats_filter"
    const val map_location_button = "map_location_button"
    const val map_status_message = "map_status_message"
    const val map_retry = "map_retry"
    /** Card of the selected game at the bottom of the Map; dragging it down closes it. */
    const val map_selected_game_card = "map_selected_game_card"
    const val map_selected_game_title = "map_selected_game_title"
    const val map_selected_game_own = "map_selected_game_own"
    const val map_selected_game_distance = "map_selected_game_distance"
    const val map_selected_game_master = "map_selected_game_master"
    const val map_view_game_details = "map_view_game_details"
    const val game_details_dialog = "game_details_dialog"
    const val game_details_close = "game_details_close"
    const val game_details_place = "game_details_place"
    const val game_details_description = "game_details_description"
    const val game_details_member = "game_details_member"
    const val map_join_button = "map_join_button"
    const val map_join_progress = "map_join_progress"
    const val map_join_error = "map_join_error"
    const val map_join_needs_connection = "map_join_needs_connection"
    const val group_joined_dialog = "group_joined_dialog"
    const val group_joined_message = "group_joined_message"
    const val group_joined_back = "group_joined_back"
    const val group_joined_close = "group_joined_close"

    const val dice_offline_screen = "dice_offline_screen"
    const val dice_offline_close = "dice_offline_close"
    const val dice_offline_selected_type = "dice_offline_selected_type"
    const val dice_offline_range = "dice_offline_range"
    const val dice_offline_die = "dice_offline_die"
    const val dice_offline_result = "dice_offline_result"
    const val dice_offline_result_detail = "dice_offline_result_detail"
    const val dice_offline_modifier_value = "dice_offline_modifier_value"
    const val dice_offline_modifier_decrease = "dice_offline_modifier_decrease"
    const val dice_offline_modifier_increase = "dice_offline_modifier_increase"
    const val dice_offline_roll = "dice_offline_roll"
    const val dice_offline_error = "dice_offline_error"
    const val dice_offline_error_dismiss = "dice_offline_error_dismiss"
    const val dice_offline_shake_toggle = "dice_offline_shake_toggle"
    const val dice_offline_count_value = "dice_offline_count_value"
    const val dice_offline_count_decrease = "dice_offline_count_decrease"
    const val dice_offline_count_increase = "dice_offline_count_increase"
    const val dice_offline_die_values = "dice_offline_die_values"

    const val invite_button = "game_management_invite"
    const val group_members_button = "game_management_group_members"
    const val plan_session_button = "game_management_plan_session"
    const val group_next_session = "game_management_next_session"

    const val plan_session_loading = "plan_session_loading"
    const val plan_session_date = "plan_session_date"
    const val plan_session_time = "plan_session_time"
    const val plan_session_place = "plan_session_place"
    const val plan_session_pick_on_map = "plan_session_pick_on_map"
    const val plan_session_place_picked = "plan_session_place_picked"
    const val plan_session_pick_needs_name = "plan_session_pick_needs_name"
    const val plan_session_picker = "plan_session_picker"
    const val plan_session_picker_pin = "plan_session_picker_pin"
    const val plan_session_picker_confirm = "plan_session_picker_confirm"
    const val plan_session_picker_cancel = "plan_session_picker_cancel"
    const val plan_session_seats = "plan_session_seats"
    const val plan_session_show_on_map = "plan_session_show_on_map"
    const val plan_session_save = "plan_session_save"
    const val plan_session_cancel = "plan_session_cancel"
    const val plan_session_confirm_cancel = "plan_session_confirm_cancel"
    const val plan_session_discard_dialog = "plan_session_discard_dialog"
    const val plan_session_discard_confirm = "plan_session_discard_confirm"
    const val plan_session_discard_cancel = "plan_session_discard_cancel"
    const val plan_session_error = "plan_session_error"
    const val plan_session_retry = "plan_session_retry"
    const val plan_session_needs_connection = "plan_session_needs_connection"
    const val join_group_button = "game_management_join_group"
    const val invite_dialog = "invite_dialog"
    const val invite_close = "invite_close"
    const val invite_code = "invite_code"
    const val invite_loading = "invite_loading"
    const val invite_retry = "invite_retry"
    const val invite_error = "invite_error"
    const val invite_copy = "invite_copy"
    const val invite_share = "invite_share"
    const val invite_regenerate = "invite_regenerate"
    const val invite_regenerate_cancel = "invite_regenerate_cancel"
    const val invite_regenerate_confirm = "invite_regenerate_confirm"
    const val join_dialog = "join_dialog"
    const val join_close = "join_close"
    const val join_code_field = "join_code_field"
    const val join_error = "join_error"
    const val join_submit = "join_submit"
    const val join_loading = "join_loading"
    const val join_cancel = "join_cancel"

    const val help_button = "help_button"
    const val help_sheet = "help_sheet"
    const val help_next = "help_next"
    const val help_done = "help_done"
    const val help_page_indicator = "help_page_indicator"
    const val help_illustration = "help_illustration"

    /** Tag of the help page at [index] (0 for the first page) in a help sheet. */
    fun helpPage(index: Int) = "help_page_$index"

    const val enter_workspace_button = "enter_workspace_button"
    const val play_button = "play_button"
    const val workspace_actions_fab = "workspace_actions_fab"
    const val workspace_create_item = "workspace_create_item"
    const val workspace_create_item_dialog = "create_item_dialog"
    const val workspace_create_item_folder = "create_item_folder"
    const val workspace_create_item_character = "create_item_character"
    const val workspace_create_item_text = "create_item_text"
    const val workspace_create_item_image = "create_item_image"
    const val workspace_create_item_cancel = "create_item_cancel"
    const val workspace_create_item_personal_root_hint = "create_item_personal_root_hint"
    const val workspace_create_item_share_tip = "create_item_share_tip"
    const val workspace_add_file = "workspace_add_file"
    const val workspace_add_files_dialog = "add_files_dialog"
    const val workspace_add_files_list = "add_files_list"
    const val workspace_add_files_done = "add_files_done"
    const val workspace_create_folder_dialog = "create_folder_dialog"
    const val workspace_create_folder_name_input = "create_folder_name_input"
    const val workspace_create_folder_confirm = "create_folder_confirm"
    const val workspace_create_folder_progress = "create_folder_progress"
    const val workspace_create_folder_cancel = "create_folder_cancel"
    const val workspace_edit_item_dialog = "edit_item_dialog"
    const val workspace_edit_item_name_input = "edit_item_name_input"
    const val workspace_edit_item_save = "edit_item_save"
    const val workspace_edit_item_progress = "edit_item_progress"
    const val workspace_edit_item_cancel = "edit_item_cancel"
    const val workspace_remove_item_dialog = "remove_item_dialog"
    const val workspace_remove_item_message = "remove_item_message"
    const val workspace_remove_item_confirm = "remove_item_confirm"
    const val workspace_remove_item_progress = "remove_item_progress"
    const val workspace_remove_item_cancel = "remove_item_cancel"
    const val workspace_operation_progress = "workspace_operation_progress"
    const val workspace_loading = "workspace_loading"
    const val workspace_summary = "workspace_summary"
    const val workspace_empty = "workspace_empty"

    fun workspaceItem(fileId: String) = "workspace_item_$fileId"

    /** Tag of the type icon of the workspace card of [fileId]. */
    fun workspaceItemIcon(fileId: String) = "workspace_item_icon_$fileId"

    fun workspaceItemTitle(fileId: String) = "workspace_item_title_$fileId"

    fun workspaceItemDescription(fileId: String) = "workspace_item_description_$fileId"

    fun workspaceEdit(fileId: String) = "workspace_edit_$fileId"

    fun workspaceRemove(fileId: String) = "workspace_remove_$fileId"

    fun workspaceVisibility(fileId: String) = "workspace_visibility_$fileId"

    /** Tag of the selection button for [diceName] (e.g. "D20"). */
    fun diceOfflineSelect(diceName: String) = "dice_offline_select_$diceName"

    /** Tag of the button choosing the roll mode [modeName] (e.g. "ADVANTAGE"). */
    fun diceOfflineMode(modeName: String) = "dice_offline_mode_$modeName"

    const val game_gm_list = "game_gm_list"
    const val game_gm_loading = "game_gm_loading"
    const val game_gm_error = "game_gm_error"
    const val game_gm_empty_combat = "game_gm_empty_combat"
    const val game_gm_empty_npcs = "game_gm_empty_npcs"
    const val game_gm_empty_documents = "game_gm_empty_documents"
    const val game_gm_documents_error = "game_gm_documents_error"
    const val game_gm_documents_retry = "game_gm_documents_retry"
    const val game_gm_document_reader = "game_gm_document_reader"
    const val game_gm_document_close = "game_gm_document_close"
    const val game_gm_document_unreadable = "game_gm_document_unreadable"
    const val game_gm_document_gone = "game_gm_document_gone"
    const val game_gm_document_loading = "game_gm_document_loading"
    const val game_gm_add_combatant = "game_gm_add_combatant"
    const val game_gm_add_combatant_dialog = "game_gm_add_combatant_dialog"
    const val game_gm_add_combatant_confirm = "game_gm_add_combatant_confirm"
    const val game_gm_no_sheets = "game_gm_no_sheets"
    const val game_gm_sheet_list = "game_gm_sheet_list"
    const val game_gm_initiative_field = "game_gm_initiative_field"
    const val game_gm_initiative_dialog = "game_gm_initiative_dialog"
    const val game_gm_initiative_save = "game_gm_initiative_save"
    const val game_gm_start_game = "game_gm_start_game"
    const val game_gm_start_game_progress = "game_gm_start_game_progress"
    const val game_gm_needs_connection = "game_gm_needs_connection"
    const val game_gm_combat_needs_connection = "game_gm_combat_needs_connection"
    const val game_gm_game_in_progress = "game_gm_game_in_progress"
    const val game_gm_start_combat = "game_gm_start_combat"
    const val game_gm_next_turn = "game_gm_next_turn"
    const val game_gm_end_combat = "game_gm_end_combat"
    const val game_gm_dice = "game_gm_dice"
    const val game_gm_soundboard = "game_gm_soundboard"
    const val game_gm_hidden_sections = "game_gm_hidden_sections"

    fun gameGmCombatant(id: String) = "game_gm_combatant_$id"

    fun gameGmCombatantInitiative(id: String) = "game_gm_combatant_initiative_$id"

    fun gameGmCombatantEditInitiative(id: String) = "game_gm_combatant_edit_initiative_$id"

    fun gameGmCombatantRemove(id: String) = "game_gm_combatant_remove_$id"

    fun gameGmEnemyIncrease(id: String) = "game_gm_enemy_increase_$id"

    fun gameGmEnemyDecrease(id: String) = "game_gm_enemy_decrease_$id"

    /** Tag of a player's sheet in the add-combatant dialog. */
    fun gameGmPlayerSheet(sheetId: String) = "game_gm_player_sheet_$sheetId"

    /** Tag of one of the GM's sheets, used as an enemy template, in the add-combatant dialog. */
    fun gameGmEnemySheet(sheetId: String) = "game_gm_enemy_sheet_$sheetId"

    fun gameActivity(id: String) = "game_activity_$id"

    fun gameGmNpc(id: String) = "game_gm_npc_$id"

    /** Tag of the row of the group document [id] in the GM game screen. */
    fun gameGmDocument(id: String) = "game_gm_document_$id"

    /** Tag of the "Hidden" mark on the row of the group document [id]. */
    fun gameGmDocumentHidden(id: String) = "game_gm_document_hidden_$id"

    /** Tag of the button hiding the GM dashboard section [key] (e.g. "combat"). */
    fun gameGmHide(key: String) = "game_gm_hide_$key"

    /** Tag of the button restoring the hidden GM dashboard section [key]. */
    fun gameGmRestore(key: String) = "game_gm_restore_$key"

    const val group_management_loading = "group_management_loading"
    const val group_management_working = "group_management_working"
    const val group_management_error = "group_management_error"
    const val group_management_delete = "group_management_delete"
    const val group_management_leave = "group_management_leave"
    const val group_management_confirm = "group_management_confirm"
    const val group_management_cancel = "group_management_cancel"
    const val group_management_retry = "group_management_retry"
    const val group_management_edit_description = "group_management_edit_description"
    const val group_management_description_dialog = "group_management_description_dialog"
    const val group_management_description_close = "group_management_description_close"
    const val group_management_description_field = "group_management_description_field"
    const val group_management_description_save = "group_management_description_save"
    const val group_management_description_cancel = "group_management_description_cancel"
    const val group_management_needs_connection = "group_management_needs_connection"
    const val group_management_description_needs_connection =
        "group_management_description_needs_connection"
    const val group_management_cover = "group_management_cover"
    const val group_management_cover_picture = "group_management_cover_picture"
    const val group_management_choose_cover = "group_management_choose_cover"
    const val group_cover_dialog = "group_cover_dialog"
    const val group_cover_close = "group_cover_close"
    const val group_cover_loading = "group_cover_loading"
    const val group_cover_empty = "group_cover_empty"
    const val group_cover_remove = "group_cover_remove"
    const val group_cover_needs_connection = "group_cover_needs_connection"

    /** One image of the cover picker. */
    fun groupCoverImage(fileId: String) = "group_cover_image_$fileId"

    /** The picture of one image of the cover picker, drawn over its default icon once loaded. */
    fun groupCoverImagePicture(fileId: String) = "group_cover_image_picture_$fileId"

    /** The check mark on the image of the cover picker that is the current cover. */
    fun groupCoverImageSelected(fileId: String) = "group_cover_image_selected_$fileId"

    /** Tag of the row of the group member [uid] on the group management screen. */
    fun groupManagementMember(uid: String) = "group_management_member_$uid"

    /** Tag of the avatar of the group member [uid] on the group management screen. */
    fun groupManagementAvatar(uid: String) = "group_management_avatar_$uid"

    /**
     * Tag of the profile picture inside the avatar of the group member [uid], when they have one.
     */
    fun groupManagementPicture(uid: String) = "group_management_picture_$uid"

    /** Tag of the button removing the player [uid] on the group management screen. */
    fun groupManagementRemove(uid: String) = "group_management_remove_$uid"

    /** The info button of the group [groupId]'s card on the Campaigns screen. */
    fun campaignGroupDetails(groupId: String) = "campaign_group_details_$groupId"

    /**
     * The cover of the group [groupId], drawn over the top banner of its card on the Campaigns
     * screen when the group has one.
     */
    fun campaignCover(groupId: String) = "campaign_cover_$groupId"

    /** The top banner of the group [groupId]'s card on the Campaigns screen. */
    fun campaignBanner(groupId: String) = "campaign_banner_$groupId"

    /** The fade from the bottom of the group [groupId]'s cover into its Campaigns card. */
    fun campaignCoverFade(groupId: String) = "campaign_cover_fade_$groupId"

    const val soundboard_loading = "soundboard_loading"
    const val soundboard_error = "soundboard_error"
    const val soundboard_retry = "soundboard_retry"
    const val soundboard_empty = "soundboard_empty"
    const val soundboard_edit = "soundboard_edit"
    const val soundboard_content = "soundboard_content"
    const val soundboard_open_list = "soundboard_open_list"
    const val soundboard_ambience_volume = "soundboard_ambience_volume"
    const val soundboard_ambience_mute = "soundboard_ambience_mute"
    const val soundboard_effects_volume = "soundboard_effects_volume"
    const val soundboard_effects_mute = "soundboard_effects_mute"
    const val soundboard_volume_error = "soundboard_volume_error"
    const val soundboard_track_menu = "soundboard_track_menu"
    const val soundboard_play_pause = "soundboard_play_pause"
    const val soundboard_preparing = "soundboard_preparing"
    const val soundboard_elapsed = "soundboard_elapsed"
    const val soundboard_looping = "soundboard_looping"
    const val soundboard_looping_on = "soundboard_looping_on"
    const val soundboard_looping_off = "soundboard_looping_off"
    const val soundboard_ambience_error = "soundboard_ambience_error"
    const val soundboard_effects_grid = "soundboard_effects_grid"
    const val soundboard_effects_error = "soundboard_effects_error"

    /** Tag of the soundboard's tab for the playlist with [id]. */
    fun soundboardPlaylist(id: String) = "soundboard_playlist_$id"

    /** Tag of the track menu item playing the track whose audio has [audioId]. */
    fun soundboardTrack(audioId: String) = "soundboard_track_$audioId"

    /** Tag of the button of the sound effect whose audio has [audioId]. */
    fun soundboardEffect(audioId: String) = "soundboard_effect_$audioId"

    const val soundboard_list_content = "soundboard_list_content"
    const val soundboard_list_count = "soundboard_list_count"
    const val soundboard_list_add = "soundboard_list_add"
    const val soundboard_list_empty = "soundboard_list_empty"
    const val soundboard_list_new = "soundboard_list_new"
    const val soundboard_list_delete_dialog = "soundboard_list_delete_dialog"
    const val soundboard_list_delete_message = "soundboard_list_delete_message"
    const val soundboard_list_delete_confirm = "soundboard_list_delete_confirm"
    const val soundboard_list_delete_progress = "soundboard_list_delete_progress"
    const val soundboard_list_delete_cancel = "soundboard_list_delete_cancel"
    const val soundboard_list_delete_needs_connection = "soundboard_list_delete_needs_connection"

    /** Tag of the card of the listed soundboard with [id]. */
    fun soundboardListItem(id: String) = "soundboard_list_item_$id"

    /** Tag of the edit button of the listed soundboard with [id]. */
    fun soundboardListEdit(id: String) = "soundboard_list_edit_$id"

    /** Tag of the delete button of the listed soundboard with [id]. */
    fun soundboardListDelete(id: String) = "soundboard_list_card_delete_$id"

    /** Tag of the open arrow of the listed soundboard with [id]. */
    fun soundboardListOpen(id: String) = "soundboard_list_open_$id"

    const val soundboard_edit_loading = "soundboard_edit_loading"
    const val soundboard_edit_error = "soundboard_edit_error"
    const val soundboard_edit_retry = "soundboard_edit_retry"
    const val soundboard_edit_content = "soundboard_edit_content"
    const val soundboard_edit_name = "soundboard_edit_name"
    const val soundboard_edit_add_playlist = "soundboard_edit_add_playlist"
    const val soundboard_edit_playlist_name = "soundboard_edit_playlist_name"
    const val soundboard_edit_remove_playlist = "soundboard_edit_remove_playlist"
    const val soundboard_edit_add_track = "soundboard_edit_add_track"
    const val soundboard_edit_add_track_progress = "soundboard_edit_add_track_progress"
    const val soundboard_edit_track_error = "soundboard_edit_track_error"
    const val soundboard_edit_add_sound = "soundboard_edit_add_sound"
    const val soundboard_edit_add_sound_progress = "soundboard_edit_add_sound_progress"
    const val soundboard_edit_effect_error = "soundboard_edit_effect_error"
    const val soundboard_edit_save = "soundboard_edit_save"
    const val soundboard_edit_save_progress = "soundboard_edit_save_progress"
    const val soundboard_edit_save_error = "soundboard_edit_save_error"
    const val soundboard_edit_discard_dialog = "soundboard_edit_discard_dialog"
    const val soundboard_edit_discard_confirm = "soundboard_edit_discard_confirm"
    const val soundboard_edit_discard_cancel = "soundboard_edit_discard_cancel"

    /** Tag of the editable name of the track whose audio has [audioId]. */
    fun soundboardEditTrackName(audioId: String) = "soundboard_edit_track_name_$audioId"

    /** Tag of the remove button of the track whose audio has [audioId]. */
    fun soundboardEditTrackRemove(audioId: String) = "soundboard_edit_track_remove_$audioId"

    /** Tag of the editable name of the effect whose audio has [audioId]. */
    fun soundboardEditEffectName(audioId: String) = "soundboard_edit_effect_name_$audioId"

    /** Tag of the remove button of the effect whose audio has [audioId]. */
    fun soundboardEditEffectRemove(audioId: String) = "soundboard_edit_effect_remove_$audioId"

    /** Tag of the drag handle of the track whose audio has [audioId]. */
    fun soundboardEditTrackDrag(audioId: String) = "soundboard_edit_track_drag_$audioId"

    /** Tag of the drag handle of the effect whose audio has [audioId]. */
    fun soundboardEditEffectDrag(audioId: String) = "soundboard_edit_effect_drag_$audioId"

    /** Tag of the search result item with [fileId]. */
    fun searchResult(fileId: String) = "document_search_result_$fileId"

    const val notification_bell = "notification_bell"
    const val notification_unread_badge = "notification_unread_badge"
    const val notification_mark_all = "notification_mark_all"
    const val notification_mark_all_dialog = "notification_mark_all_dialog"
    const val notification_mark_all_confirm = "notification_mark_all_confirm"
    const val notification_mark_all_cancel = "notification_mark_all_cancel"
    const val notification_list = "notification_list"
    const val notification_loading = "notification_loading"
    const val notification_empty = "notification_empty"
    const val notification_signed_out = "notification_signed_out"
    const val notification_error = "notification_error"
    const val notification_retry = "notification_retry"
    const val notification_snackbar = "notification_snackbar"
    const val notification_snackbar_dismiss = "notification_snackbar_dismiss"

    /** Tag of the notification row with [notificationId]. */
    fun notificationItem(notificationId: String) = "notification_item_$notificationId"

    /** Tag of the "Mark as read" action of the unread notification row with [notificationId]. */
    fun notificationMarkAsRead(notificationId: String) = "notification_mark_as_read_$notificationId"

    /** Tag of the unread dot shown on the notification row with [notificationId]. */
    fun notificationUnreadDot(notificationId: String) = "notification_unread_dot_$notificationId"
  }
}
