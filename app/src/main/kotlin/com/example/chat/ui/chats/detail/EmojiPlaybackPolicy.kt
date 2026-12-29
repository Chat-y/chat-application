package com.example.chat.ui.chats.detail

/** Display format/size level (port of parsed_emoji_span.dart's EmojiDisplayMode). */
enum class EmojiDisplayMode { inline, jumboSingle, mediumFew, mediumMany, reaction, picker }

/** Preserve the owner's expressive emoji loops; cap inline/picker playback regardless of asset source. */
internal object EmojiPlaybackPolicy {
    fun wantsAnimation(mode: EmojiDisplayMode, animatedArt: Boolean, animate: Boolean, reduced: Boolean): Boolean =
        animatedArt && animate && !reduced && mode != EmojiDisplayMode.reaction

    fun expressive(mode: EmojiDisplayMode): Boolean =
        mode == EmojiDisplayMode.jumboSingle || mode == EmojiDisplayMode.mediumFew || mode == EmojiDisplayMode.mediumMany

    fun plays(mode: EmojiDisplayMode, requested: Boolean, hasSlot: Boolean): Boolean =
        requested && mode != EmojiDisplayMode.reaction && (expressive(mode) || hasSlot)
}
