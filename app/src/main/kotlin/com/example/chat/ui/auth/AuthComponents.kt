package com.example.chat.ui.auth

import com.example.chat.ui.kit.specOrSnap
import com.example.chat.ui.core.components.auth.ChatyUiTokens

import androidx.compose.foundation.relocation.bringIntoViewRequester
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.example.chat.core.theme.ThemeConfig
import com.example.chat.core.theme.argbWithAlpha
import com.example.chat.ui.theme.LocalAppColors

private fun c(argb: Long): Color = Color(argb)

/** Back button with a 48dp target, also used by a few pages outside sign-in. */
@Composable
fun AuthBackButton(onClick: () -> Unit) {
    com.example.chat.ui.core.components.auth.ChatyBackButton(onClick, com.example.chat.ui.theme.LocalThemeConfig.current)
}

/** Rounded text input field with label and placeholder (AuthTextField). */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AuthTextField(
    label: String,
    hintText: String,
    theme: ThemeConfig,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    obscureText: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    error: String? = null,
    prefixIcon: (@Composable () -> Unit)? = null,
    suffixIcon: (@Composable () -> Unit)? = null,
    capsule: Boolean = false,
    microMotion: Boolean = capsule,
    readOnly: Boolean = false,
    imeAction: ImeAction = ImeAction.Next,
    onDone: (() -> Unit)? = null,
    autofillTypes: List<String> = emptyList(),
    /** Shown under the field while there is no error. */
    supporting: String? = null,
) {
    com.example.chat.ui.core.components.auth.AuthInputPrivacy {
    val authCopy = com.example.chat.core.i18n.rememberAuthCopy()
    val colors = LocalAppColors.current
    val autofill = androidx.compose.ui.platform.LocalAutofill.current
    val autofillTree = androidx.compose.ui.platform.LocalAutofillTree.current
    val currentChange by androidx.compose.runtime.rememberUpdatedState(onValueChange)
    val node = remember(autofillTypes) { androidx.compose.ui.autofill.AutofillNode(autofillTypes = autofillTypes.mapNotNull { value ->
        androidx.compose.ui.autofill.AutofillType.entries.firstOrNull { it.name == value }
    }, onFill = { currentChange(it) }) }
    androidx.compose.runtime.DisposableEffect(node, autofillTree) {
        if (autofillTypes.isNotEmpty() && !readOnly) autofillTree += node
        onDispose { autofillTree.children.remove(node.id) }
    }
    var capsLockOn by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val bringIntoView = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val focusScope = androidx.compose.runtime.rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val reduced = com.example.chat.ui.kit.rememberChatyReduceMotion()
    val focusTint by androidx.compose.animation.animateColorAsState(
        targetValue = if (focused) c(theme.accentColor) else colors.foreground.copy(alpha = 0.07f),
        animationSpec = androidx.compose.animation.core.tween(if (reduced) 0 else com.example.chat.ui.kit.ChatyMotion.fastMs),
        label = authCopy("auth-focus-outline"),
    )
    // The label sits above the field at all times, so it is never hidden by what is typed.
    val fieldFill = com.example.chat.ui.kit.chatyTileColor()
    val fieldInk = fieldFill.toArgb()
    Column(modifier = modifier.padding(vertical=ChatyUiTokens.touchGap / 2)) {
        Text(
            label,
            color = com.example.chat.ui.auth.authReadable(theme, theme.secondaryTextColor),
            fontSize = ChatyUiTokens.text13,
            fontWeight = FontWeight.W600,
            modifier = Modifier.padding(start = ChatyUiTokens.space4),
        )
        Spacer(Modifier.height(ChatyUiTokens.space8))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            readOnly = readOnly,
            modifier = Modifier.fillMaxWidth()
                .onPreviewKeyEvent { capsLockOn = it.nativeKeyEvent.isCapsLockOn; false }
                .onGloballyPositioned { node.boundingBox = it.boundsInWindow() }
                .bringIntoViewRequester(bringIntoView)
                .onFocusChanged { state ->
                    if (state.isFocused) focusScope.launch { bringIntoView.bringIntoView() }
                    else if(!readOnly && keyboardType in listOf(KeyboardType.Email,KeyboardType.Ascii,KeyboardType.Uri) && value != value.trim()) currentChange(value.trim())
                    if (autofillTypes.isNotEmpty() && !readOnly) {
                        if (state.isFocused) autofill?.requestAutofillForNode(node) else autofill?.cancelAutofillForNode(node)
                    }
                }.heightIn(min = AuthCapsuleTokens.controlHeight).testTag("auth-field-" + label.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-'))
                .semantics { contentDescription = label },
            placeholder = {
                Text(
                    hintText,
                    color = Color(AuthPresentationPolicy.readableText(theme.secondaryTextColor.toInt(), fieldInk)),
                    fontSize = ChatyUiTokens.text14,
                )
            },
            visualTransformation = if (obscureText) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction, autoCorrect = keyboardType != KeyboardType.Password),
            keyboardActions = KeyboardActions(
                onNext = { if (!focus.moveFocus(FocusDirection.Next)) focus.clearFocus() },
                onDone = { focus.clearFocus(); onDone?.invoke() }),
            isError = error != null,
            supportingText = (error ?: if (capsLockOn && keyboardType == KeyboardType.Password) authCopy("Caps Lock is on") else supporting)?.let { message -> {
                Text(authCopy(message), color = if (error != null) com.example.chat.ui.auth.authReadable(theme, theme.dangerColor)
                    else com.example.chat.ui.auth.authReadable(theme, theme.secondaryTextColor), fontSize = ChatyUiTokens.text12)
            } },
            leadingIcon = prefixIcon,
            trailingIcon = suffixIcon ?: if(value.contains('@') && keyboardType==KeyboardType.Email && error==null && com.example.chat.core.validators.ChatyValidators.validateEmail(value)==null) ({
                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.checkCircle,size=ChatyUiTokens.space20,color=com.example.chat.ui.auth.authReadable(theme, theme.accentColor),semanticLabel=authCopy("Valid email format"))
            }) else null,
            singleLine = true,
            interactionSource = interaction,
            shape = authFieldShape(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color(AuthPresentationPolicy.readableText(theme.primaryTextColor.toInt(),fieldInk)),
                unfocusedTextColor = Color(AuthPresentationPolicy.readableText(theme.primaryTextColor.toInt(),fieldInk)),
                focusedContainerColor = fieldFill,
                unfocusedContainerColor = fieldFill,
                errorContainerColor = fieldFill,
                focusedBorderColor = if (microMotion) focusTint else c(theme.accentColor),
                // No hard outline at rest; the accent ring eases in on focus (owner, 2026-12-25).
                unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                errorBorderColor = c(theme.dangerColor),
                cursorColor = c(theme.accentColor),
            ),
        )
    }
    }
}

/** Solid primary rounded button (AuthPrimaryButton). */
@Composable
fun AuthPrimaryButton(
    text: String,
    theme: ThemeConfig,
    onClick: () -> Unit,
    isLoading: Boolean = false,
    capsule: Boolean = false,
    enabled: Boolean = true,
) {
    val authCopy = com.example.chat.core.i18n.rememberAuthCopy()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = com.example.chat.ui.kit.rememberChatyReduceMotion()
    // A1-31: after 8 s of waiting, say so next to the spinner (timeout unchanged).
    var stillTrying by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(isLoading) {
        stillTrying = false
        if (isLoading) { kotlinx.coroutines.delay(8_000L); stillTrying = true }
    }
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (pressed && !reduced) .97f else 1f,
        com.example.chat.ui.kit.ChatySprings.release.specOrSnap(reduced), label = authCopy("auth-press"))
    Button(
        onClick = onClick,
        interactionSource = interaction,
        enabled = enabled && !isLoading,
        modifier = Modifier.fillMaxWidth().padding(vertical=ChatyUiTokens.touchGap / 2).graphicsLayer { scaleX = scale; scaleY = scale }.heightIn(min = if (capsule) AuthCapsuleTokens.controlHeight else ChatyUiTokens.space52),
        shape = com.example.chat.ui.theme.LocalChatyForm.current.actionShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = c(theme.accentColor),
            contentColor = c(AuthPresentationPolicy.readableText(theme.onAccentColor.toInt(), theme.accentColor.toInt()).toLong() and 0xffffffffL),
            // Prior: disabledContainerColor = c(argbWithAlpha(theme.accentColor, 0.6)),
            // Prior: disabledContentColor = c(theme.onAccentColor),
            // A1-45: was accent at 0.6 alpha (looked almost enabled)
            disabledContainerColor = c(argbWithAlpha(theme.accentColor, 0.3)),
            disabledContentColor = c(argbWithAlpha(theme.primaryTextColor, 0.6)),
        ),
        elevation = null,
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(ChatyUiTokens.space22),
                strokeWidth = ChatyUiTokens.space2_2,
                color = androidx.compose.material3.LocalContentColor.current,
            )
            Spacer(Modifier.width(ChatyUiTokens.space8))
            if (!stillTrying) Text(authCopy("Working..."), fontSize = ChatyUiTokens.text16, fontWeight = FontWeight.Bold)
            else {
                Text(authCopy("Still trying…"), fontSize = ChatyUiTokens.text14,
                    modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
            }
        } else {
            Text(authCopy(text), fontSize = ChatyUiTokens.text16, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

/** Quieter button on a tile, for the action next to the main one. */
@Composable
fun AuthSecondaryButton(text: String, theme: ThemeConfig, onClick: () -> Unit, enabled: Boolean = true) {
    val authCopy = com.example.chat.core.i18n.rememberAuthCopy()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = com.example.chat.ui.kit.rememberChatyReduceMotion()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (pressed && !reduced) .97f else 1f, com.example.chat.ui.kit.ChatySprings.release.specOrSnap(reduced), label = "authSecondaryPress")
    val fill = com.example.chat.ui.kit.chatyTileColor()
    Button(
        onClick = onClick, enabled = enabled, interactionSource = interaction, elevation = null,
        modifier = Modifier.fillMaxWidth().padding(vertical=ChatyUiTokens.touchGap / 2).graphicsLayer { scaleX = scale; scaleY = scale }.heightIn(min = ChatyUiTokens.space52),
        shape = com.example.chat.ui.theme.LocalChatyForm.current.actionShape,
        colors = ButtonDefaults.buttonColors(containerColor = fill, disabledContainerColor = fill,
            contentColor = authReadable(theme, theme.primaryTextColor, com.example.chat.ui.theme.chatyTileArgb(theme)),
            disabledContentColor = c(argbWithAlpha(theme.primaryTextColor, 0.5))),
    ) {
        Text(authCopy(text), fontSize = ChatyUiTokens.text16, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Divider with centered 'Or' (AuthOrDivider). */
@Composable
fun AuthOrDivider(theme: ThemeConfig) {
    val authCopy = com.example.chat.core.i18n.rememberAuthCopy()
    val colors = LocalAppColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(modifier = Modifier.weight(1f), thickness = ChatyUiTokens.space1, color = colors.divider)
        Text(
            "Or",
            color = com.example.chat.ui.auth.authReadable(theme, theme.secondaryTextColor),
            fontSize = ChatyUiTokens.text13,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = ChatyUiTokens.space16),
        )
        HorizontalDivider(modifier = Modifier.weight(1f), thickness = ChatyUiTokens.space1, color = colors.divider)
    }
}

/** The brand mark. [type] and [height] are kept for existing callers. */
@Composable
fun AuthIllustration(@Suppress("UNUSED_PARAMETER") type: String, @Suppress("UNUSED_PARAMETER") theme: ThemeConfig, @Suppress("UNUSED_PARAMETER") height: Int = 180) {
    Box(Modifier.fillMaxWidth().padding(vertical = ChatyUiTokens.space16), contentAlignment = Alignment.Center) { AuthBrandMark(ChatyUiTokens.space76) }
}

/** Shared control sizes. */
internal object AuthCapsuleTokens {
    val tapTarget = ChatyUiTokens.space48
    const val checkboxMs = 180
    val controlHeight = ChatyUiTokens.space56
    val shape = CircleShape
}

/** Resolve through the persisted selected pack, including per-icon variants. */
@Composable
internal fun AuthRoleIcon(role: String, theme: ThemeConfig, label: String? = null, color: Color = c(theme.secondaryTextColor)) {
    val authCopy = com.example.chat.core.i18n.rememberAuthCopy()
    val id = when (role) {
        "workspace" -> com.example.chat.ui.icons.ChatyIconId.workspace
        "eye" -> com.example.chat.ui.icons.ChatyIconId.eye
        "eyeOff" -> com.example.chat.ui.icons.ChatyIconId.eyeOff
        "info" -> com.example.chat.ui.icons.ChatyIconId.info
        "phone" -> com.example.chat.ui.icons.ChatyIconId.phone
        else -> com.example.chat.ui.icons.ChatyIconId.mail
    }
    com.example.chat.ui.icons.ChatyIcon(id, size = ChatyUiTokens.space20, color = color, semanticLabel = label)
}
