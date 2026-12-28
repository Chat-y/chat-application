@file:OptIn(ExperimentalLayoutApi::class)

package com.example.chat.ui.chats.detail

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.kit.ChatyHapticsPort
import kotlinx.coroutines.launch

/** Display format/size level (port of parsed_emoji_span.dart's
 *  EmojiDisplayMode). */
enum class EmojiDisplayMode { inline, jumboSingle, mediumFew, mediumMany, reaction, picker }

/** Token representing either normal text or an emoji (ParsedEmojiSpan). */
sealed class ParsedEmojiSpan {
    abstract val rawText: String
    abstract val isEmoji: Boolean
    abstract val normalizedUnicode: String

    data class Text(override val rawText: String) : ParsedEmojiSpan() {
        override val isEmoji = false
        override val normalizedUnicode = rawText
    }

    data class Emoji(override val rawText: String, override val normalizedUnicode: String) :
        ParsedEmojiSpan() {
        override val isEmoji = true
    }
}

/** Exact port of ChatyEmojiParser (emoji_parser.dart): same Unicode ranges,
 *  ZWJ/flag/keycap handling, normalize() strips U+FE0E/U+FE0F like
 *  emoji_registry.dart:87-91. */
object ChatyEmojiParser {
    private val emojiRegex = Regex(
        "(?:[\\x{1F600}-\\x{1F64F}]|[\\x{1F300}-\\x{1F5FF}]|[\\x{1F680}-\\x{1F6FF}]|" +
            "[\\x{1F700}-\\x{1F77F}]|[\\x{1F780}-\\x{1F7FF}]|[\\x{1F800}-\\x{1F8FF}]|" +
            "[\\x{1F900}-\\x{1F9FF}]|[\\x{1FA00}-\\x{1FA6F}]|[\\x{1FA70}-\\x{1FAFF}]|" +
            "[\\x{2600}-\\x{26FF}]|[\\x{2700}-\\x{27BF}]|" +
            "[\\x{2B50}\\x{2B55}\\x{2934}\\x{2935}\\x{2B05}\\x{2B06}\\x{2B07}\\x{3030}\\x{303D}\\x{3297}\\x{3299}]|" +
            "[\\x{1F1E6}-\\x{1F1FF}]{2}|[0-9#*]\\uFE0F?\\u20E3)" +
            "(?:[\\x{1F3FB}-\\x{1F3FF}])?(?:[\\uFE0E\\uFE0F])?" +
            "(?:\\x{200D}(?:[\\x{1F600}-\\x{1F64F}]|[\\x{1F300}-\\x{1F5FF}]|[\\x{1F680}-\\x{1F6FF}]|" +
            "[\\x{1F900}-\\x{1F9FF}]|[\\x{1FA70}-\\x{1FAFF}]|[\\x{2600}-\\x{26FF}]|[\\x{2700}-\\x{27BF}])" +
            "(?:[\\x{1F3FB}-\\x{1F3FF}])?(?:[\\uFE0E\\uFE0F])?)*",
    )

    private fun normalize(emoji: String): String =
        if (emoji.isEmpty()) emoji
        else emoji.replace("\uFE0F", "").replace("\uFE0E", "").trim()

    fun parse(text: String): List<ParsedEmojiSpan> {
        if (text.isEmpty()) return emptyList()
        val spans = mutableListOf<ParsedEmojiSpan>()
        var lastIndex = 0
        for (match in emojiRegex.findAll(text)) {
            if (match.range.first > lastIndex) {
                spans.add(ParsedEmojiSpan.Text(text.substring(lastIndex, match.range.first)))
            }
            val raw = match.value
            spans.add(ParsedEmojiSpan.Emoji(rawText = raw, normalizedUnicode = normalize(raw)))
            lastIndex = match.range.last + 1
        }
        if (lastIndex < text.length) {
            spans.add(ParsedEmojiSpan.Text(text.substring(lastIndex)))
        }
        return spans
    }

    fun emojiOnlyCount(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        var count = 0
        for (span in parse(trimmed)) {
            if (!span.isEmoji) {
                if (span.rawText.trim().isNotEmpty()) return 0
            } else {
                count++
            }
        }
        return count
    }

    fun resolveEmojiOnlyDisplayMode(text: String): EmojiDisplayMode? {
        val count = emojiOnlyCount(text)
        if (count == 0) return null
        if (count == 1) return EmojiDisplayMode.jumboSingle
        if (count <= 3) return EmojiDisplayMode.mediumFew
        if (count <= 6) return EmojiDisplayMode.mediumMany
        return EmojiDisplayMode.inline
    }
}

/** Exact port of ChatyEmojiPlaybackManager (chaty_emoji_playback_manager.dart):
 *  newly seen message emojis auto-play once; scroll/rebuild storms don't
 *  retrigger. */
object ChatyEmojiPlaybackManager {
    private val playedInstanceKeys = HashSet<String>()
    private val activelyPlayingKeys = HashSet<String>()

    private fun makeKey(messageId: String, emojiIndex: Int) = "${messageId}_$emojiIndex"

    @Synchronized
    fun shouldAutoPlay(messageId: String, emojiIndex: Int): Boolean {
        if (messageId.isEmpty()) return true
        return !playedInstanceKeys.contains(makeKey(messageId, emojiIndex))
    }

    @Synchronized
    fun notifyAnimationStarted(messageId: String, emojiIndex: Int) {
        if (messageId.isEmpty()) return
        activelyPlayingKeys.add(makeKey(messageId, emojiIndex))
    }

    @Synchronized
    fun notifyAnimationCompleted(messageId: String, emojiIndex: Int) {
        if (messageId.isEmpty()) return
        val key = makeKey(messageId, emojiIndex)
        activelyPlayingKeys.remove(key)
        playedInstanceKeys.add(key)
    }

    @Synchronized
    fun isCompleted(messageId: String, emojiIndex: Int): Boolean {
        if (messageId.isEmpty()) return false
        return playedInstanceKeys.contains(makeKey(messageId, emojiIndex))
    }

    @Synchronized
    fun resetMessage(messageId: String) {
        playedInstanceKeys.removeAll { it.startsWith("${messageId}_") }
        activelyPlayingKeys.removeAll { it.startsWith("${messageId}_") }
    }

    @Synchronized
    fun clearAll() {
        playedInstanceKeys.clear()
        activelyPlayingKeys.clear()
    }
}

/** Bounce curve of AnimatedEmojiView (animated_emoji_view.dart:58-86):
 *  360ms, 1.0 -> 1.28 easeOutBack (weight 45) -> 0.92 easeInOut (weight 30)
 *  -> 1.0 easeOut (weight 25). */
private val bounceSpec = keyframes<Float> {
    durationMillis = 360
    1.0f at 0 using EaseOutBack
    1.28f at 162 using EaseInOut
    0.92f at 270 using EaseOut
    1.0f at 360
}

/** Port of AnimatedEmojiView (animated_emoji_view.dart:135-220): streamed Noto Lottie for the
 *  609-entry registry (ChatyAnimatedEmojiAsset), static glyph when
 *  animations are off / style non-animated / registry miss - the exact Dart
 *  chain. MediaQuery.disableAnimations maps to the animator-duration-scale
 *  check in [animationsDisabled]. */
/** At most this many emoji animations play at once on a screen; the rest show their first frame. */
/** Slots for the emoji picker's own animations (owner, 2026-12-25), kept apart from the message pool. */
internal object PickerEmojiBudget {
    private const val MAX = 20
    private val playing = java.util.concurrent.atomic.AtomicInteger(0)
    fun tryAcquire(): Boolean {
        while (true) {
            val now = playing.get()
            if (now >= MAX) return false
            if (playing.compareAndSet(now, now + 1)) return true
        }
    }
    fun release() { playing.updateAndGet { (it - 1).coerceAtLeast(0) } }
}

internal object AnimatedEmojiBudget {
    // Owner, 2026-12-25 (build 31): opening a chat lagged and stopped. The old check only counted animations that
    // had already started, so every emoji composed in the first frame saw "room left" and all of them decoded and
    // played at once. A slot is now reserved the moment an emoji asks, and given back when it leaves the screen.
    private const val MAX = 6
    private val playing = java.util.concurrent.atomic.AtomicInteger(0)
    fun tryAcquire(): Boolean {
        while (true) {
            val now = playing.get()
            if (now >= MAX) return false
            if (playing.compareAndSet(now, now + 1)) return true
        }
    }
    fun release() { playing.updateAndGet { (it - 1).coerceAtLeast(0) } }
    // Kept for callers that only report state; they no longer change the count.
    fun started() {}
    fun stopped() {}
}

@Composable
fun AnimatedEmojiView(
    unicode: String,
    size: Float,
    animate: Boolean = true,
    interactive: Boolean = false,
    onTap: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    mode: EmojiDisplayMode = EmojiDisplayMode.inline,
    messageId: String? = null,
    emojiIndex: Int = 0,
    emojiStyle: String? = null,
) {
    val view = LocalView.current
    val savedPack = ChatyEmojiPack.rememberStyle(emojiStyle)
    // Previous server flag incorrectly disabled even locally bundled selected artwork:
    // val pack = if (ChatyPackServer.DOWNLOADABLE_PACKS_ENABLED) savedPack else ChatyEmojiPack.CHATY
    val pack = savedPack
    val packAnimated = ChatyEmojiPack.needsAnimatedDecoder(pack)
    val packPath = if (!packAnimated || ChatyEmojiPack.iosSupported()) ChatyEmojiPack.assetPathFor(pack, unicode) else null
    // Owner, 2026-12-25: the vector animations come first for Chaty Animated; the Drive set fills the rest.
    val notoPath = if (pack == ChatyEmojiPack.MICROSOFT) ChatyEmojiPack.notoAssetPath(unicode) else null
    // Own-server on-demand packs: a downloaded file wins over the bundled
    // asset; an uninstalled pack keeps the bundled path and the normal
    // fallback chain (Noto animated -> system glyph) if the APK no longer
    // ships it.
    val downloadedPath = rememberDownloadedEmojiArt(pack, unicode)
    var packUnavailable by remember(packPath, downloadedPath) { mutableStateOf(false) }
    // One animation slot per visible emoji, reserved here and released when it leaves the screen.
    // Owner, 2026-12-25 (build 31): sent emoji did not keep moving because the picker's cells used up every slot.
    // Big emoji (a message of only emoji) always loop; emoji inside text share 6 slots; the picker and reaction badges
    // show a still first frame, as in Telegram and WhatsApp.
    val bigEmoji = mode == EmojiDisplayMode.jumboSingle || mode == EmojiDisplayMode.mediumFew || mode == EmojiDisplayMode.mediumMany
    // Owner, 2026-12-25: the picker plays each emoji's animation too, so people see what they will send. The picker
    // has its own pool of slots (cells scrolled away give theirs back), so it never takes the slots messages use.
    // Reactions stay still. Previous: val stillOnly = mode == EmojiDisplayMode.picker || mode == EmojiDisplayMode.reaction
    val pickerMode = mode == EmojiDisplayMode.picker
    val stillOnly = mode == EmojiDisplayMode.reaction
    val animSlot = remember(packPath, mode) {
        booleanArrayOf((notoPath != null || packPath != null) && packAnimated && animate && !stillOnly &&
            (bigEmoji || (if (pickerMode) PickerEmojiBudget.tryAcquire() else AnimatedEmojiBudget.tryAcquire())))
    }
    val slotCounted = !bigEmoji
    androidx.compose.runtime.DisposableEffect(animSlot) { onDispose {
        if (animSlot[0] && slotCounted) { if (pickerMode) PickerEmojiBudget.release() else AnimatedEmojiBudget.release() }
        animSlot[0] = false } }
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(messageId, emojiIndex, animate) {
        if (!animate) return@LaunchedEffect
        val id = messageId
        if (id != null && id.isNotEmpty() &&
            ChatyEmojiPlaybackManager.shouldAutoPlay(id, emojiIndex)
        ) {
            ChatyEmojiPlaybackManager.notifyAnimationStarted(id, emojiIndex)
            try {
                scale.animateTo(1f, bounceSpec)
            } finally {
                ChatyEmojiPlaybackManager.notifyAnimationCompleted(id, emojiIndex)
            }
        }
    }

    Box(
        Modifier
            .size(size.dp)
            .semantics { contentDescription = "Emoji $unicode" }
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .then(
                if (interactive || onTap != null || onLongPress != null) {
                    // Dart _handleTap: haptic + bounce replay + onTap.
                    Modifier.pointerInput(messageId, emojiIndex) {
                        detectTapGestures(
                            onTap = {
                                if (interactive) {
                                    ChatyHapticsPort.light(view)
                                    scope.launch {
                                        scale.snapTo(1f)
                                        scale.animateTo(1f, bounceSpec)
                                    }
                                }
                                onTap?.invoke()
                            },
                            onLongPress = { onLongPress?.invoke() },
                        )
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Resolve the selected source before any fallback. Supplied Telegram packs
        // keep normal Unicode glyphs where their partial artwork set has no entry.
        val animationsOn = animate && !animationsDisabled()
        val lottiePath = if (pack == ChatyEmojiPack.TELEGRAM_LOTTIE) ChatyEmojiPack.lottieAssetPath(unicode) else null
        if (pack == ChatyEmojiPack.SYSTEM) {
            // Platform glyphs preserve Unicode from the keyboard/paste. Never substitute pack artwork here.
            Text(unicode, fontSize = (size * 0.82f).sp, lineHeight = (size * 0.82f).sp,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Default, maxLines = 1)
        } else if (notoPath != null) {
            NotoLottieEmoji(notoPath, size, animate = animationsOn && animSlot[0], fallback = { BundledEmojiFallback(unicode, size) })
        } else if (lottiePath != null && downloadedPath != null) {
            val composition by com.airbnb.lottie.compose.rememberLottieComposition(com.airbnb.lottie.compose.LottieCompositionSpec.File(downloadedPath))
            if (composition != null) com.airbnb.lottie.compose.LottieAnimation(
                composition = composition, isPlaying = animationsOn,
                iterations = com.airbnb.lottie.compose.LottieConstants.IterateForever,
                modifier = Modifier.size(size.dp),
            // Previous missing-composition fallback was a direct system glyph.
            ) else BundledEmojiFallback(unicode, size)
        } else if (downloadedPath != null && !packUnavailable && packAnimated) {
            // Downloaded animated pack (own server), same decode policy as bundled.
            FileAnimatedEmoji(downloadedPath, size, animate = animationsOn) { packUnavailable = true }
        } else if (downloadedPath != null && !packUnavailable && !packAnimated) {
            FileStaticEmoji(downloadedPath, size) { packUnavailable = true }
        } else if (packPath != null && !packUnavailable && packAnimated && (mode == EmojiDisplayMode.inline || stillOnly || pickerMode) && !animSlot[0]) {
            // Owner, 2026-12-25 (build 28): emoji inside text and reactions animate again, sharper. At most 8 play at
            // once across the screen; any beyond that show their first frame, which kept the freeze fixed.
            // Owner, 2026-12-25: opening a chat froze and closed after the animated set became the default. Each emoji
            // inside a message's text decoded its own animation and played it forever, so a chat full of emoji ran
            // dozens of animations at once. Emoji inside text and reactions now show the first frame from a shared
            // cache; emoji-only messages, the picker and taps still animate.
            StaticAssetEmoji(packPath, size) { packUnavailable = true }
        } else if (packPath != null && !packUnavailable && packAnimated) {
            // Chosen animated pack keeps its identity under reduced motion: static first frame, not the system glyph.
            IosAnimatedEmoji(packPath, size, animate = animationsOn && animSlot[0]) { packUnavailable = true }
        } else if (packPath != null && !packUnavailable && !packAnimated) {
            // Static pack (OpenMoji): shown in every mode; never animated.
            StaticAssetEmoji(packPath, size) { packUnavailable = true }
        } else {
            // Selected partial pack fell through: prefer lightweight bundled art before system glyphs.
            BundledEmojiFallback(unicode, size)
        }
    }
}

@Composable
private fun BundledEmojiFallback(unicode: String, size: Float) {
    // Owner, 2026-12-25 (build 31): Chaty Animated is the only set, so an emoji it lacks uses the phone's own glyph
    // (one consistent look) instead of the OpenMoji drawings. Previous: packAssetPath(OPENMOJI_PACK, unicode)
    val fallback: String? = null
    var unavailable by remember(fallback) { mutableStateOf(false) }
    if (fallback != null && !unavailable) {
        StaticAssetEmoji(fallback, size) { unavailable = true }
    } else {
            // Original final system-glyph fallback retained for unsupported Unicode.
            Text(
                unicode,
                fontSize = (size * 0.82f).sp,
                lineHeight = (size * 0.82f).sp,
                maxLines = 1,
            )
    }
}

/** Every animated emoji loops without stopping, whatever its display mode. */
internal fun emojiLoopsForever(@Suppress("UNUSED_PARAMETER") mode: EmojiDisplayMode): Boolean = true

/** Flutter MediaQuery.disableAnimations on Android maps to the animator
 *  duration scale being zeroed (Flutter engine AccessibilityBridge). */
@Composable
private fun animationsDisabled(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}

/** Port of AnimatedEmojiText (animated_emoji_text.dart): mixed text + emoji
 *  spans inline, or expressive jumbo/medium rows for emoji-only messages.
 *  onEmojiTap is the Dart VoidCallback shared by every emoji in the text. */
@Composable
fun AnimatedEmojiText(
    text: String,
    fontSize: Float,
    color: Color = Color.Unspecified,
    height: Float = 1.25f,
    animate: Boolean = true,
    enableExpressiveSizing: Boolean = true,
    messageId: String? = null,
    onEmojiTap: (() -> Unit)? = null,
    emojiStyle: String? = null,
) {
    if (text.isEmpty()) return
    val systemGlyphs = ChatyEmojiPack.rememberStyle(emojiStyle) == ChatyEmojiPack.SYSTEM

    if (enableExpressiveSizing) {
        val mode = ChatyEmojiParser.resolveEmojiOnlyDisplayMode(text)
        if (mode != null && mode != EmojiDisplayMode.inline) {
            val spans = ChatyEmojiParser.parse(text.trim()).filter { it.isEmoji }
            val emojiSize = when (mode) {
                EmojiDisplayMode.jumboSingle -> 64f
                EmojiDisplayMode.mediumFew -> 44f
                EmojiDisplayMode.mediumMany -> 32f
                else -> 24f
            }
            FlowRow(
                Modifier.padding(vertical = 4.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
            ) {
                spans.forEachIndexed { index, span ->
                    AnimatedEmojiView(
                        // Previous pack input always stripped variation selectors: span.normalizedUnicode.
                        unicode = if (systemGlyphs) span.rawText else span.normalizedUnicode,
                        size = emojiSize,
                        animate = animate,
                        interactive = true,
                        onTap = onEmojiTap,
                        mode = mode,
                        messageId = messageId,
                        emojiIndex = index,
                        emojiStyle = emojiStyle,
                    )
                }
            }
            return
        }
    }

    // Inline path (Dart :50-86): RichText with WidgetSpan per emoji,
    // inlineSize = (fontSize * 1.35).clamp(16, 36), horizontal padding 1.5.
    val spans = ChatyEmojiParser.parse(text)
    val inlineSize = (fontSize * 1.35f).coerceIn(16f, 36f)
    val inlineContent = HashMap<String, InlineTextContent>()
    var emojiIdx = 0
    val annotated = buildAnnotatedString {
        for (span in spans) {
            if (!span.isEmoji) {
                append(span.rawText)
            } else {
                val id = "emoji_${emojiIdx++}"
                appendInlineContent(id, span.rawText)
            }
        }
    }
    emojiIdx = 0
    for (span in spans) {
        if (!span.isEmoji) continue
        val index = emojiIdx++
        inlineContent["emoji_$index"] = InlineTextContent(
            Placeholder(
                width = (inlineSize + 3f).sp,
                height = (inlineSize + 3f).sp,
                placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
            ),
        ) {
            Box(Modifier.size(inlineSize.dp), contentAlignment = Alignment.Center) {
                AnimatedEmojiView(
                    // Previous pack input always stripped variation selectors: span.normalizedUnicode.
                        unicode = if (systemGlyphs) span.rawText else span.normalizedUnicode,
                    size = inlineSize,
                    animate = animate,
                    interactive = true,
                    onTap = onEmojiTap,
                    mode = EmojiDisplayMode.inline,
                    messageId = messageId,
                    emojiIndex = index,
                    emojiStyle = emojiStyle,
                )
            }
        }
    }
    BasicText(
        text = annotated,
        style = TextStyle(
            color = color,
            fontSize = fontSize.sp,
            lineHeight = (fontSize * height).sp,
        ),
        inlineContent = inlineContent,
    )
}


/**
 * One vector emoji animation (owner, 2026-12-25). Compositions are parsed once and cached by asset name, so a chat
 * full of the same emoji parses it once. With no free slot it shows the first frame, still and sharp.
 */
@Composable
internal fun NotoLottieEmoji(path: String, size: Float, animate: Boolean, fallback: @Composable () -> Unit) {
    val result = com.airbnb.lottie.compose.rememberLottieComposition(
        com.airbnb.lottie.compose.LottieCompositionSpec.Asset(path), cacheKey = path)
    val composition = result.value
    when {
        composition != null -> {
            if (animate) {
                com.airbnb.lottie.compose.LottieAnimation(
                    composition = composition,
                    iterations = com.airbnb.lottie.compose.LottieConstants.IterateForever,
                    enableMergePaths = true,
                    modifier = Modifier.size(size.dp),
                )
            } else {
                com.airbnb.lottie.compose.LottieAnimation(
                    composition = composition,
                    progress = { 0f },
                    enableMergePaths = true,
                    modifier = Modifier.size(size.dp),
                )
            }
        }
        result.isFailure -> fallback()
        else -> Box(Modifier.size(size.dp))
    }
}
