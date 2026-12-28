package com.example.chat.ui.profile

import com.example.chat.ui.kit.chatyPredictiveBack

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.example.chat.ui.navigation.ReferenceLayoutMetrics as ProfileMetrics
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Wallpaper
import com.example.chat.ui.kit.ChatyConfirmationDialog as AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.validators.ChatyValidators
import com.example.chat.data.services.ProfileMediaSource
import com.example.chat.domain.models.UserProfile
import com.example.chat.ui.theme.ChatyAsyncImage
import com.example.chat.ui.theme.LocalThemeConfig
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive

/**
 * Port of lib/features/profile/profile_edit_screen.dart (api @ 3bee780d):
 * the dedicated full-screen profile editor (Dart Rule 21).
 *  - Banner + overlapping avatar, each with a change button and the
 *    camera/gallery source sheet (exact Dart row copy).
 *  - Display name / username / about validation, phone read-only row.
 *  - Unsaved-changes discard dialog on back (exact Dart copy).
 *  - Duplicate-submission prevention while saving.
 * Media picking and persistence stay outside: the caller supplies suspend
 * callbacks the integration owner wires to ApiBackendService.updateProfile
 * (PUT /app-users/profile) and the photo-upload path. checkUsernameAvailable
 * is nullable because the custom backend exposes no username-availability
 * endpoint on the api branch; when null, the live-availability row is
 * skipped and a taken username surfaces as the server's save error, which
 * is exactly what the api-branch custom-backend path does.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ProfileEditScreen(
    user: UserProfile,
    onBack: () -> Unit,
    /** Returns the new public URL, or null when the user cancelled picking. */
    onPickAvatar: suspend (ProfileMediaSource) -> String?,
    /** Null when banner upload has no backend path (button hidden). */
    onPickBanner: (suspend (ProfileMediaSource) -> String?)? = null,
    /** Throws with a user-readable message on failure. */
    onSave: suspend (displayName: String, username: String, about: String, avatarUrl: String?, bannerUrl: String?) -> Unit,
    checkUsernameAvailable: (suspend (String) -> Boolean)? = null,
    /** Local-only preview. Never passed as avatarUrl to onSave. Host owns draft and cleanup. */
    avatarDraftPath: String? = null,
    avatarDraft: ProfileAvatarDraft? = null,
    isCurrentPreview: () -> Boolean = { true },
) {
    val theme = LocalThemeConfig.current
    val appContext = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    // Persistent inline save error (P2-02): survives a missed snackbar, cleared on next submit.
    var saveError by remember { mutableStateOf<String?>(null) }
    var justSaved by remember { mutableStateOf(false) }
    val reducedMotion = rememberReducedMotion()
    val haptic = LocalHapticFeedback.current
    // Scroll the first invalid field into view on a failed save (P5-22).
    val nameFocus = remember { BringIntoViewRequester() }
    val usernameFocus = remember { BringIntoViewRequester() }
    val aboutFocus = remember { BringIntoViewRequester() }
    // One snackbar at a time (P2-24): dismiss the current one before showing the next.
    fun show(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    var displayName by remember { mutableStateOf(user.displayName) }
    var username by remember { mutableStateOf(user.username) }
    var usernameCheckLoading by remember { mutableStateOf(false) }
    var usernameTaken by remember { mutableStateOf(false) }
    // Live availability check, debounced (report 5.1); the save path re-checks
    // against the server too, so a stale result here never decides alone.
    LaunchedEffect(username) {
        val normalized = ChatyValidators.normalizeUsername(username)
        val unchanged = normalized == ChatyValidators.normalizeUsername(user.username)
        if (unchanged || checkUsernameAvailable == null ||
            ChatyValidators.validateUsername(normalized, forRegistration = false) != null
        ) {
            usernameCheckLoading = false
            return@LaunchedEffect
        }
        usernameCheckLoading = true
        kotlinx.coroutines.delay(500)
        val taken = try {
            checkUsernameAvailable(normalized) == false
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) {
            false  // network hiccup: leave the field neutral, save re-checks
        }
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        if (isCurrentPreview()) usernameTaken = taken
        usernameCheckLoading = false
    }
    var about by remember { mutableStateOf(user.about) }
    var isSaving by remember { mutableStateOf(false) }
    var newAvatarUrl by remember { mutableStateOf<String?>(null) }
    var newBannerUrl by remember { mutableStateOf<String?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var sourceSheetFor by remember { mutableStateOf<String?>(null) } // "avatar" | "banner"

    // Exact _isDirty check from profile_edit_screen.dart.
    val isDirty = displayName.trim() != user.displayName ||
        username.trim() != user.username ||
        about.trim() != user.about ||
        avatarDraftPath != null ||
        newAvatarUrl != null ||
        newBannerUrl != null

    fun attemptBack() {
        // Saving owns the draft reader and scoped upload. Do not offer Discard until it settles.
        if (justSaved) { onBack(); return }
        if (isSaving) return
        if (!isDirty && !isSaving) onBack() else showDiscardDialog = true
    }
    val predictiveBack = com.example.chat.ui.kit.rememberChatyBackPresentation(user.id)
    // Previous registration retained inactive: BackHandler { attemptBack() }
    com.example.chat.ui.kit.ChatyPredictiveBackHandler(presentation = predictiveBack) { attemptBack() }

    val activeAvatarUrl = avatarDraftPath ?: newAvatarUrl ?: user.avatarUrl
    val activeBannerUrl = newBannerUrl ?: user.bannerUrl
    // Previous screen-wide geometry, incorrect for narrow panes:
    // val screenWidth = LocalConfiguration.current.screenWidthDp
    // val bannerHeight = (screenWidth - 32) * 9 / 16

    fun pick(source: ProfileMediaSource) {
        // Previous guard: if (isSaving) return
        if (isSaving || justSaved) return
        val target = sourceSheetFor ?: return
        sourceSheetFor = null
        val picker = if (target == "avatar") onPickAvatar else onPickBanner
        if (picker == null) return
        isSaving = true
        scope.launch {
            try {
                check(isCurrentPreview()) { appContext.getString(com.example.chat.R.string.profile_edit_account_changed) }
                val url = picker(source)
                check(isCurrentPreview()) { appContext.getString(com.example.chat.R.string.profile_edit_account_changed) }
                if (url != null) {
                    if (target == "avatar") newAvatarUrl = url else newBannerUrl = url
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (error.message?.contains("cancelled") != true) {
                    val reason = ProfileErrorMessages.friendly(appContext, error, appContext.getString(com.example.chat.R.string.profile_edit_retry))
                    show(
                        if (target == "avatar") appContext.getString(com.example.chat.R.string.profile_edit_prepare_photo_failed, reason)
                        else appContext.getString(com.example.chat.R.string.profile_edit_prepare_cover_failed, reason),
                    )
                }
            } finally {
                isSaving = false
            }
        }
    }

    // P1-17: use the shared reference-counted guard so overlapping sensitive screens cannot clear each other's flag.
    com.example.chat.ui.kit.ProtectSensitiveWindow()
    // P5-42: event handlers use the context captured above.
    fun save() {
        // Previous guard: if (isSaving || !isCurrentPreview()) return
        if (isSaving || justSaved || !isCurrentPreview()) return
        saveError = null
        // Inline validators from profile_edit_screen.dart.
        // NFC-normalised, bidi controls stripped (P2-11, P3-20).
        val name = sanitizeDisplayName(displayName)
        if (name.isEmpty()) {
            show(appContext.getString(com.example.chat.R.string.profile_edit_err_name_empty))  // was: "Display name cannot be empty"
            scope.launch { nameFocus.bringIntoView() }
            return
        }
        if (name.length < 2) {
            show(appContext.getString(com.example.chat.R.string.profile_edit_err_name_short))  // was: "Must be at least 2 characters"
            scope.launch { nameFocus.bringIntoView() }
            return
        }
        ChatyValidators.validateUsername(username)?.let {
            show(ProfileValidationCopy.localize(appContext, it))
            scope.launch { usernameFocus.bringIntoView() }
            return
        }
        ChatyValidators.validateBio(about)?.let {
            show(ProfileValidationCopy.localize(appContext, it))
            scope.launch { aboutFocus.bringIntoView() }
            return
        }
        val normalized = ChatyValidators.normalizeUsername(username)
        val unchanged = normalized == ChatyValidators.normalizeUsername(user.username)
        if (!unchanged && usernameTaken) {
            show(appContext.getString(com.example.chat.R.string.profile_edit_err_username_unavailable))  // was: "Please select an available username before saving."
            return
        }
        isSaving = true
        scope.launch {
            try {
                // Live availability re-check at save time when a checker is
                // wired (mirrors the Dart save-time re-check).
                if (!unchanged && checkUsernameAvailable != null &&
                    checkUsernameAvailable(normalized) == false
                ) {
                    usernameTaken = true
                    isSaving = false
                    return@launch
                }
                check(isCurrentPreview()) { appContext.getString(com.example.chat.R.string.profile_edit_account_changed) }
                onSave(name, normalized, about.trim(), newAvatarUrl, newBannerUrl)
                check(isCurrentPreview()) { appContext.getString(com.example.chat.R.string.profile_edit_account_changed) }
                isSaving = false
                justSaved = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                snackbar.showSnackbar(appContext.getString(com.example.chat.R.string.profile_edit_saved_snackbar))  // was: "Profile updated."
                onBack()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                isSaving = false
                val message = appContext.getString(com.example.chat.R.string.profile_edit_save_failed,
                    ProfileErrorMessages.friendly(appContext, error, appContext.getString(com.example.chat.R.string.profile_edit_retry), isSave = true))
                saveError = message
                if (isCurrentPreview()) show(message)
            } finally { isSaving = false }
        }
    }

    Scaffold(
        modifier = Modifier.chatyPredictiveBack(predictiveBack, enabled = !isSaving),
        containerColor = Color(theme.backgroundColor),
        snackbarHost = { com.example.chat.ui.kit.ChatyNoticeHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { attemptBack() }) {
                        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.back,
                            semanticLabel = appContext.getString(com.example.chat.R.string.profile_edit_back),
                            color = Color(theme.primaryTextColor),
                        )
                    }
                },
                title = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_title), color = Color(theme.primaryTextColor), modifier = Modifier.semantics { heading() }) },  // was: "Edit Profile"
                actions = {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(20.dp)
                                .padding(end = 12.dp)
                                .semantics {
                                    contentDescription = appContext.getString(com.example.chat.R.string.profile_edit_saving)
                                    liveRegion = LiveRegionMode.Polite
                                },
                            strokeWidth = 2.2.dp,
                        )
                    } else if (justSaved) {
                        // Brief success mark in place of Save (peak-end, P2-44/P5-10).
                        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.check,
                            semanticLabel = appContext.getString(com.example.chat.R.string.profile_edit_saved),
                            color = Color(theme.accentColor),
                            modifier = Modifier.padding(end = 12.dp).size(24.dp),
                        )
                    } else {
                        FilledTonalButton(
                            onClick = { save() },
                            modifier = Modifier.padding(end = 12.dp),
                        ) { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_save)) }  // was: "Save"
                    }
                },
            )
        },
        // P1-41: bottom-anchored full-width Save (Fitts / thumb reach); the top-bar Save above is kept.
        bottomBar = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                androidx.compose.material3.Button(
                    onClick = { save() },
                    enabled = !isSaving && !justSaved,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_save)) }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            // Match Settings: use measured banner width, with the avatar at its lower edge.
            // Previous parent: Box(Modifier.fillMaxWidth().height((bannerHeight + 72).dp))
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = ProfileMetrics.profileHeaderHorizontalDp.dp, vertical = ProfileMetrics.profileHeaderVerticalDp.dp)) {
            val bannerWidth = maxWidth.coerceAtLeast(0.dp)
            // Previous height: if (bannerWidth > 480.dp) 180.dp else bannerWidth * 9f / 16f
            val bannerHeight = profileBannerHeight(bannerWidth)
            Box(Modifier.fillMaxWidth().padding(bottom = ProfileMetrics.profileAvatarOverlapDp.dp)) {
            Box(Modifier.fillMaxWidth().height(bannerHeight)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        // Previous: .height(bannerHeight.dp).padding(start = 16.dp, end = 16.dp, top = 12.dp)
                        .height(bannerHeight)
                        // Previous corner: .clip(RoundedCornerShape(20.dp))
                        .clip(profileBannerShape())
                        .background(Color(theme.cardColor)),
                ) {
                    val bannerPlaceholder: @Composable () -> Unit = {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(theme.accentColor).copy(alpha = 0.18f),
                                            Color(theme.cardColor),
                                        ),
                                    ),
                                ),
                        )
                    }
                    // Previous banner renderer: ProfileSizedImage
                    ProfileBannerMedia(
                        url = activeBannerUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        placeholder = bannerPlaceholder,
                        error = bannerPlaceholder,
                    )
                    if (onPickBanner != null) {
                        IconButton(
                            // Previous action: onClick = { if (!isSaving) sourceSheetFor = "banner" },
                            onClick = { if (!isSaving && !justSaved) sourceSheetFor = "banner" },
                            // Previous enabled state: enabled = !isSaving,
                            enabled = !isSaving && !justSaved,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .background(Color(theme.surfaceColor).copy(alpha = 0.85f), CircleShape),
                        ) {
                            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.wallpaper,
                                semanticLabel = appContext.getString(com.example.chat.R.string.profile_edit_cover),
                                color = Color(theme.primaryTextColor),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                // Avatar overlapping the bottom-center edge.
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        // Previous: .offset(y = 10.dp) below the oversized parent.
                        .offset(y = ProfileMetrics.profileAvatarOverlapDp.dp),
                ) {
                    Box(
                        Modifier
                            // Previous: .size(96.dp).border(3.5.dp, Color(theme.surfaceColor), CircleShape)
                            .size(ProfileMetrics.profileAvatarOuterDp.dp)
                            .border(ProfileMetrics.profileAvatarRingDp.dp, com.example.chat.ui.theme.LocalAppColors.current.background, CircleShape)
                            // Match Settings: 92dp OUTER, 4dp ring, 84dp actual photo.
                            .padding(ProfileMetrics.profileAvatarRingDp.dp)
                            .clip(CircleShape)
                            .background(Color(theme.accentColor).copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val avatarFallback: @Composable () -> Unit = {
                            Text(
                                user.avatarInitials.ifEmpty { "U" },
                                color = Color(theme.accentColor),
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (avatarDraft != null) {
                            // Local drafts are owned by the scoped host, not a remote image request.
                            // The keyed child is replaced immediately on draft/account replacement.
                            androidx.compose.runtime.key(avatarDraft) {
                                LocalAvatarDraftPreview(avatarDraft, isCurrentPreview)
                            }
                        } else {
                            ProfileSizedImage(
                                url = activeAvatarUrl,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                placeholder = avatarFallback,
                                error = avatarFallback,
                            )
                        }
                    }
                    // 48dp touch target (P1-34); the 34dp visual circle is drawn inside it.
                    IconButton(
                        // Previous action: onClick = { if (!isSaving) sourceSheetFor = "avatar" },
                        onClick = { if (!isSaving && !justSaved) sourceSheetFor = "avatar" },
                        // Previous enabled state: enabled = !isSaving,
                        enabled = !isSaving && !justSaved,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .semantics { contentDescription = appContext.getString(com.example.chat.R.string.profile_edit_photo) }
                            .size(48.dp),
                    ) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .border(2.5.dp, Color(theme.surfaceColor), CircleShape)
                                .background(Color(theme.accentColor), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.camera,
                                semanticLabel = null,
                                color = Color(theme.onAccentColor),
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
            }

            } // Measured banner/overlap host.
            } // Reserve the same 40dp avatar extension as Settings.
            Spacer(Modifier.height(12.dp))

            Column(
                Modifier
                    .padding(horizontal = 20.dp)
                    // Inline error expands smoothly; snaps when system animations are off.
                    .animateContentSize(animationSpec = if (reducedMotion) snap() else tween(180)),
            ) {
                saveError?.let { message ->
                    Text(
                        message,
                        color = Color(theme.dangerColor),
                        fontSize = 13.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                // P5-07: group header.
                Text(
                    androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_group_identity),
                    color = Color(theme.accentColor),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp).semantics { heading() },
                )
                OutlinedTextField(
                    value = displayName,
                    // Previous input handler: onValueChange = { if (it.length <= 50) displayName = it },
                    onValueChange = { if (!isSaving && !justSaved && it.length <= 50) displayName = it },
                    // Previous enabled state: enabled = !isSaving,
                    enabled = !isSaving && !justSaved,
                    label = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_display_name)) },  // was: "Display Name"
                    placeholder = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_display_name_hint)) },  // was: "Enter your full name"
                    leadingIcon = { com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.profile, semanticLabel = null) },
                    supportingText = { Text(appContext.getString(com.example.chat.R.string.profile_character_counter, displayName.length, 50)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.fillMaxWidth().bringIntoViewRequester(nameFocus),
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        // Previous input guard: if (it.length <= 30) {
                        if (!isSaving && !justSaved && it.length <= 30) {
                            username = it
                            usernameTaken = false
                        }
                    },
                    // Previous enabled state: enabled = !isSaving,
                    enabled = !isSaving && !justSaved,
                    label = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_username)) },  // was: "Username"
                    placeholder = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_username_hint)) },  // was: "Choose a unique username"
                    prefix = { Text("@") },
                    leadingIcon = {
//Icon(Icons.Outlined.AlternateEmail, contentDescription = null)
                    com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.atSign, Icons.Outlined.AlternateEmail, contentDescription = null) },
                    isError = usernameTaken,
                    supportingText = {
                        Text(
                            if (usernameTaken) appContext.getString(com.example.chat.R.string.profile_edit_username_taken)
                            else if (usernameCheckLoading) appContext.getString(com.example.chat.R.string.profile_edit_username_checking)
                            else appContext.getString(com.example.chat.R.string.profile_character_counter, username.length, 30),
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().bringIntoViewRequester(usernameFocus),
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = about,
                    // Previous input handler: onValueChange = { if (it.length <= 140) about = it },
                    onValueChange = { if (!isSaving && !justSaved && it.length <= 140) about = it },
                    // Previous enabled state: enabled = !isSaving,
                    enabled = !isSaving && !justSaved,
                    label = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_about)) },  // was: "About / Status"
                    placeholder = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_about_hint)) },  // was: "Say something about yourself or current mood"
                    leadingIcon = { com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.info, semanticLabel = null) },
                    // Announce only at 120 and 140 characters, not per keystroke (P2-45).
                    supportingText = {
                        Text(
                            appContext.getString(com.example.chat.R.string.profile_character_counter, about.length, 140),
                            modifier = Modifier.semantics {
                                if (about.length == 120 || about.length == 140) {
                                    liveRegion = LiveRegionMode.Polite
                                }
                            },
                        )
                    },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().bringIntoViewRequester(aboutFocus),
                )
                Spacer(Modifier.height(16.dp))
                // P5-07: group header.
                Text(
                    androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_group_contact),
                    color = Color(theme.accentColor),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp).semantics { heading() },
                )
                OutlinedTextField(
                    value = if (user.phone.isBlank()) appContext.getString(com.example.chat.R.string.profile_edit_not_set) else "${user.phone} · ${if (user.phoneVerified) appContext.getString(com.example.chat.R.string.profile_edit_verified) else appContext.getString(com.example.chat.R.string.profile_edit_unverified)}",
                    onValueChange = {},
                    enabled = false,
                    label = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_phone)) },  // was: "Phone Number"
                    leadingIcon = { com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.callAudio, semanticLabel = null) },
                    supportingText = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_phone_managed)) },  // was: "Phone number is managed via Account settings"
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                // P3-07: visibility note. States only what the code does today: media is stored at public links.
                Spacer(Modifier.height(12.dp))
                Text(
                    androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_visibility_note),
                    color = Color(theme.secondaryTextColor),
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // Exact _promptImageSource sheet copy from profile_edit_screen.dart.
    sourceSheetFor?.let { target ->
        ModalBottomSheet(dragHandle = { com.example.chat.ui.kit.ChatySheetGrabber() }, tonalElevation = 0.dp, containerColor = com.example.chat.ui.theme.LocalAppColors.current.surfaceElevated, shape = com.example.chat.ui.kit.ChatyModalShape, onDismissRequest = { sourceSheetFor = null }) {
            Text(
                if (target == "avatar") appContext.getString(com.example.chat.R.string.profile_edit_change_photo) else appContext.getString(com.example.chat.R.string.profile_edit_change_banner),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    // P1-39: name the sheet pane; AT announcement/focus behavior needs device validation.
                    // Previous: .semantics { heading() }
                    .semantics {
                        heading()
                        paneTitle = if (target == "avatar") appContext.getString(com.example.chat.R.string.profile_edit_change_photo) else appContext.getString(com.example.chat.R.string.profile_edit_change_banner)
                    }
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            )
            ListItem(
                headlineContent = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_capture_image)) },  // was: "Capture Image"
                supportingContent = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_capture_image_desc)) },  // was: "Use camera to take a new photo"
                leadingContent = { com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.camera, semanticLabel = null) },
                modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button) { pick(ProfileMediaSource.camera) },
            )
            ListItem(
                headlineContent = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_pick_gallery)) },  // was: "Pick / Choose from Gallery"
                supportingContent = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_pick_gallery_desc)) },  // was: "Select an image from device gallery"
                leadingContent = { com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.gallery, semanticLabel = null) },
                modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button) { pick(ProfileMediaSource.gallery) },
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showDiscardDialog) {
        // Exact ChatyConfirmDialog copy from profile_edit_screen.dart.
        AlertDialog(shape = com.example.chat.ui.kit.ChatyModalShape,
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_discard_title)) },  // was: "Discard changes?"
            text = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_discard_body)) },  // was: "You have unsaved changes that will be lost."
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onBack()
                    },
                ) { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_discard), color = Color(theme.dangerColor)) }  // was: "Discard"
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.profile_edit_keep_editing)) }  // was: "Keep Editing"
            },
        )
    }
}


/** Bounded local-only preview. Bitmap is left to GC after disposal rather than recycled
 * while Compose's renderer might still hold it. No private path/URI is logged or displayed. */
@Composable
private fun LocalAvatarDraftPreview(draft: ProfileAvatarDraft, isCurrent: () -> Boolean) {
    val previewContext = androidx.compose.ui.platform.LocalContext.current
    data class Preview(val bitmap: android.graphics.Bitmap? = null, val failed: Boolean = false)
    val currentCheck = androidx.compose.runtime.rememberUpdatedState(isCurrent)
    val state = androidx.compose.runtime.produceState(Preview(), draft) {
        try {
            val bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                check(currentCheck.value()) { "Account changed." }
                val bytes = draft.readBytes() // serialized with owner close/delete
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                check(bounds.outWidth > 0 && bounds.outHeight > 0) { "Invalid local photo." }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 512) sample *= 2
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
                    android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
                    ?: error("Could not decode local photo.")
            }
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (currentCheck.value()) value = Preview(bitmap = bitmap)
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { if (currentCheck.value()) value = Preview(failed = true) }
    }.value
    when {
        state.bitmap != null -> androidx.compose.foundation.Image(
            bitmap = state.bitmap.asImageBitmap(),
            contentDescription = previewContext.getString(com.example.chat.R.string.profile_preview_label),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        state.failed -> Text(previewContext.getString(com.example.chat.R.string.profile_preview_unavailable), fontSize = 12.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        else -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
    }
}

private val BIDI_CONTROLS = Regex("[\u200E\u200F\u202A-\u202E\u2066-\u2069]")

/** NFC-normalise and strip bidi override/isolate controls so names cannot be spoofed. */
private fun sanitizeDisplayName(raw: String): String =
    java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFC).replace(BIDI_CONTROLS, "").trim()

// Superseded availability/save callbacks retained inactive for audit:
//     LaunchedEffect(username) {
//         val normalized = ChatyValidators.normalizeUsername(username)
//         val unchanged = normalized == ChatyValidators.normalizeUsername(user.username)
//         if (unchanged || checkUsernameAvailable == null ||
//             ChatyValidators.validateUsername(normalized, forRegistration = false) != null
//         ) {
//             usernameCheckLoading = false
//             return@LaunchedEffect
//         }
//         usernameCheckLoading = true
//         kotlinx.coroutines.delay(500)
//         usernameTaken = try {
//             checkUsernameAvailable(normalized) == false
//         } catch (_: Exception) {
//             false  // network hiccup: leave the field neutral, save re-checks
//         }
//         usernameCheckLoading = false
//     }
//     fun save() {
//         if (isSaving) return
//         saveError = null
//         // Inline validators from profile_edit_screen.dart.
//         // NFC-normalised, bidi controls stripped (P2-11, P3-20).
//         val name = sanitizeDisplayName(displayName)
//         if (name.isEmpty()) {
//             show(appContext.getString(com.example.chat.R.string.profile_edit_err_name_empty))  // was: "Display name cannot be empty"
//             scope.launch { nameFocus.bringIntoView() }
//             return
//         }
//         if (name.length < 2) {
//             show(appContext.getString(com.example.chat.R.string.profile_edit_err_name_short))  // was: "Must be at least 2 characters"
//             scope.launch { nameFocus.bringIntoView() }
//             return
//         }
//         ChatyValidators.validateUsername(username)?.let {
//             show(it)
//             scope.launch { usernameFocus.bringIntoView() }
//             return
//         }
//         ChatyValidators.validateBio(about)?.let {
//             show(it)
//             scope.launch { aboutFocus.bringIntoView() }
//             return
//         }
//         val normalized = ChatyValidators.normalizeUsername(username)
//         val unchanged = normalized == ChatyValidators.normalizeUsername(user.username)
//         if (!unchanged && usernameTaken) {
//             show(appContext.getString(com.example.chat.R.string.profile_edit_err_username_unavailable))  // was: "Please select an available username before saving."
//             return
//         }
//         isSaving = true
//         scope.launch {
//             try {
//                 // Live availability re-check at save time when a checker is
//                 // wired (mirrors the Dart save-time re-check).
//                 if (!unchanged && checkUsernameAvailable != null &&
//                     checkUsernameAvailable(normalized) == false
//                 ) {
//                     usernameTaken = true
//                     isSaving = false
//                     return@launch
//                 }
//                 onSave(name, normalized, about.trim(), newAvatarUrl, newBannerUrl)
//                 isSaving = false
//                 justSaved = true
//                 haptic.performHapticFeedback(HapticFeedbackType.LongPress)
//                 snackbar.showSnackbar(appContext.getString(com.example.chat.R.string.profile_edit_saved_snackbar))  // was: "Profile updated."
//                 onBack()
//             } catch (cancelled: kotlinx.coroutines.CancellationException) {
//                 throw cancelled
//             } catch (error: Exception) {
//                 isSaving = false
//                 val message = "Could not save profile. " +
//                     ProfileErrorMessages.friendly(appContext, error, "Please try again.", isSave = true)
//                 saveError = message
//                 show(message)
//             }
//         }
//     }
//

// Previous resource call sites retained for source history:
//                  check(isCurrentPreview()) { "Account changed. Reopen profile settings." }
//                  check(isCurrentPreview()) { "Account changed. Reopen profile settings." }
//                      val reason = ProfileErrorMessages.friendly(error, "Please try again.")
//                          if (target == "avatar") "Could not prepare profile photo. $reason"
//                          else "Could not prepare cover photo. $reason",
//      // P5-42: context for string resources used from non-composable save() code.
//      val appContext = androidx.compose.ui.platform.LocalContext.current
//                  check(isCurrentPreview()) { "Account changed. Reopen profile settings." }
//                  check(isCurrentPreview()) { "Account changed. Reopen profile settings." }
//                  val message = "Could not save profile. " +
//                      ProfileErrorMessages.friendly(error, "Please try again.", isSave = true)
//                              semanticLabel = "Back",
//                                      contentDescription = "Saving profile"
//                              semanticLabel = "Saved",
//                                  semanticLabel = "Edit cover photo",
//                              .semantics { contentDescription = "Edit profile photo" }
//                              if (usernameTaken) "This username is already taken"
//                              else if (usernameCheckLoading) "Checking availability..."
//                      value = if (user.phone.isBlank()) "Not set" else "${user.phone} · ${if (user.phoneVerified) "Verified" else "Unverified"}",
//                  if (target == "avatar") "Change Profile Photo" else "Change Banner Photo",
//                          paneTitle = if (target == "avatar") "Change Profile Photo" else "Change Banner Photo"

// Previous localization paths retained:
//                     val reason = ProfileErrorMessages.friendly(error, appContext.getString(com.example.chat.R.string.profile_edit_retry))
//                     ProfileErrorMessages.friendly(error, appContext.getString(com.example.chat.R.string.profile_edit_retry), isSave = true))
// //                     ProfileErrorMessages.friendly(error, "Please try again.", isSave = true)

// Previous profile copy retained:
//             show(it)
//             show(it)
//                     supportingText = { Text("${displayName.length}/50") },
//                             else "${username.length}/30",
//                             "${about.length}/140",
//             contentDescription = "Local profile photo preview",
//         state.failed -> Text("Photo preview unavailable", fontSize = 12.sp,
