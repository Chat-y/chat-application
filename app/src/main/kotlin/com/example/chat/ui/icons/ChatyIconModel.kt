package com.example.chat.ui.icons

/**
 * The ten icon packs, in the order the picker shows them.
 *
 * [storedId] is what gets saved. It never changes, even if a title does. The default keeps the value that
 * existing installs already have on disk.
 */
enum class ChatyIconThemeId(val title: String, val description: String, val storedId: String) {
    original("Chaty Original", "Rounded line icons with soft corners. This is the default.", "Hugeicons Free"),
    roundedSolid("Classic Chat", "Filled, rounded shapes. Inspired by WhatsApp.", "roundedSolid"),
    cleanOutline("Social Outline", "Even outlines with simple shapes. Inspired by Instagram.", "cleanOutline"),
    airyLine("Aero", "Light, open outlines. Inspired by Telegram.", "airyLine"),
    evenOutline("Secure", "Small, neat outlines with solid badges. Inspired by Signal.", "evenOutline"),
    boldRound("One", "Thick, rounded lines that are easy to see. Inspired by Samsung One UI.", "boldRound"),
    materialExpressive("Material Expressive", "Rounded outlines that fill in when selected. Inspired by Material Design 3.", "materialExpressive"),
    cupertino("Cupertino", "Thin, balanced outlines. Inspired by Apple's style.", "cupertino"),
    fineLine("Minimal Pro", "The thinnest lines, for a quiet look.", "fineLine"),
    liquidGlass("Liquid Glass", "See-through shapes in two layers, like tinted glass.", "liquidGlass");

    companion object {
        private val strip = Regex("[\\s_\\-,]+")
        private fun norm(s: String) = s.trim().lowercase().replace(strip, "")

        /** Packs from earlier versions, by every name they were saved under, mapped to the closest current pack. */
        private val retired: Map<String, ChatyIconThemeId> = buildMap {
            fun old(to: ChatyIconThemeId, vararg names: String) = names.forEach { put(norm(it), to) }
            old(original, "hugeiconsFree", "Hugeicons Free", "Chaty Sigil", "Chaty Orbit", "orbit")
            old(cleanOutline, "Majesticons Line", "Pikaicons Stroke", "Clean outline, Instagram-inspired")
            old(roundedSolid, "Majesticons Solid", "Pikaicons Solid", "Rounded solid, WhatsApp-inspired")
            old(roundedSolid, "Monolithic Cutout", "softGeometry", "Pixel Precision", "sharpSolid")
            old(airyLine, "Phosphor Regular", "Organic Motion", "liquidMotion", "Light line, Telegram-inspired")
            old(evenOutline, "Signal Language", "signalPulse", "Compact outline, Signal-inspired")
            old(boldRound, "Expressive Ink", "inkFlow")
            old(fineLine, "Precision Contour", "precisionLine", "Technical Blueprint", "neoMinimal", "Origami Geometry", "prismEdge", "technical")
            old(liquidGlass, "Sculpted Volume", "sculptedDuotone", "twoTone")
        }

        private val current: Map<String, ChatyIconThemeId> = buildMap {
            for (pack in ChatyIconThemeId.entries) { put(norm(pack.name), pack); put(norm(pack.title), pack); put(norm(pack.storedId), pack) }
        }

        /** Resolves any saved value, including ones from earlier versions. Unknown values give the default pack. */
        fun fromString(value: String?): ChatyIconThemeId {
            val key = norm(value ?: return original)
            return current[key] ?: retired[key] ?: original
        }
    }
}

/** Canonical semantic identifiers for all Chaty system icons. */
enum class ChatyIconId {
    chats, updates, calls, profile, tasks, groups, desktop, more, moreOptions, search, settings, close, check, tune, chevronRight, back, send, emoji, attachment, attachmentPlus, microphone, microphoneOff, pin, unpin, archive, lock, unlock, mute, unmute, favourite, favouriteFilled, delete, reply, forward, edit, copy, share, camera, cameraFlip, cameraShutter, cameraFlashOn, cameraFlashOff, gallery, callAudio, callVideo, callVideoOff, callEnd, cameraSwitch, screenShare, screenShareStop, speaker, earpiece, signal, messageCheckSingle, messageCheckDouble, messageClock, pictureInPicture, autoAwesome, fullscreen, fullscreenExit, openInNew, clear, addTask, editOutline, videoCam, voiceCall, logout, deleteOutline, schedule, scheduleSend, sync, checkSingle, checkDouble, errorOutline, pause, playArrow, musicNote, mail, eye, eyeOff, workspace, info, star, starFilled, report, block, selectAll, rotateRight, rotateLeft, reset, add, wallpaper, palette, markRead, markUnread, unarchive, ghost, translate, home, shield, fingerprint, atSign, chevronDown, chevronUp, textFormat, paint, dialpad, personAdd, layout, storage, wifi, permissions, backup, clean, widgets, touch, qrCode, link, history, calendar, folder, document, notifications, notificationsOff, checkCircle, addCircle, minusCircle, groupAdd, replyAll, key, menu, grid, list, location, download, upload, quote, poll, refresh, notificationDot, personSearch, contacts, clipboard, crop, filter, speed, stories, waveform, layers, alignTop, freeze, style, deleteSweep, checklist, searchOff, mediaError, badge, deviceLock, keyboard, timer, personOff, playCircle, sidebar, pattern, password, paintFill, cloudOff, cast, sun, moon, arrowUp, arrowRight, minus, locate, restore, undo, help, warning, cut, pinCode, organization, organizationAdd, personRemove, keyOff, syncProblem, mediaLibrary, devices, cloudDownload, entry, profileCard, contactLabel, forwardInbox, dock, bubbleChart, premium, bolt, backspace, campaign, speakerGroup, ringVolume, robot, mosaic, gif, carousel, hd, subtitles, toggle, radial, extension, screenshot, cube, brain, corner, online, layersOff, community, science, mapPin, shuffle, repeat, repeatOne, replayTen, forwardTen, fit, aspectRatio, videoLibrary, photoAdd, fileOpen, fileUpload, headphones, headset, bluetooth, usb, ethernet, wifiOff, cloudCheck, cloudSync, language, swipe, callIncoming, callOutgoing, callMissed, shieldMoon, diamond, animation, numberOne, verified, medal, lightbulb, angleRoute, airplane, inbox, calendarOff, manageSearch, moveDown, alignBottom, addBox, alarm, alarmAdd, fileRules, kanban, note, lockReset, phone, tv, navigation, reactionAdd, presenceDot, rupee, symbols, hourglass, paw, food, radioOn, radioOff, sportsBall, callDataSaver, channelOff, voicemail, onlineRing, fabChat, callPrivacy, appearancePreview, conversationActionBar, conversationFontSize, profileWallpaper, proximitySensor, cameraNone, cameraFaceDogFilter, cameraBeautySoftSmooth, cameraBeautyPorcelain, cameraBeautyWarmBlush, cameraBeautyRadiant, cameraBeautyGoldenHour, cameraBeautyIvory, cameraBeautyDewy, cameraBeautySunsetGlow, cameraBeautyCleanLook, cameraBeautyPeachy, cameraCineTealOrange, cameraCineNoir, cameraCineHollywood, cameraCineDystopia, cameraCineMoodyBlue, cameraCineMatrixGreen, cameraCineWarmVintage, cameraCineColdThriller, cameraCineSepiaDrama, cameraCineBlockbuster, cameraCineIndiePastel, cameraCineDesertDune, cameraRetroVhsTape, cameraRetroPolaroid600, cameraRetroKodakPortra, cameraRetroFujiVelvia, cameraRetroSuper8, cameraRetroMonochromeHighContrast, cameraRetroCyanotype, cameraRetroVaporwave80s, cameraRetroDuotoneMagenta, cameraRetroKodachrome, cameraRetroLomoVignette, cameraRetroBleachBypass, cameraRetroCrossProcess, cameraRetroSilverGelatin, cameraRetroWarmAmber, cameraCyberNeonGlow, cameraCyberLaserCyan, cameraCyberGlitchFlux, cameraCyberHoloGrid, cameraCyberSynthwave, cameraCyberEmeraldCore, cameraCyberSolarFlare, cameraCyberAuroraBorealis, cameraCyberPlasmaPink, cameraCyberDeepVoid, cameraFaceSparkles, cameraFaceHeartsFloat, cameraFacePartyConfetti, cameraFaceNeonCrown, cameraFaceComicSketch, cameraFacePixelRetro, cameraFaceAngelHalo, cameraFaceSunglassesAviator, cameraBgPortraitBlur, cameraBgVirtualOffice, cameraBgGradientStudio, cameraBeautyRoseGlow, cameraBeautySilk, cameraBeautyBronze, cameraBeautyPearl, cameraBeautyVelvet, cameraBeautyHoney, cameraCineEmeraldCity, cameraCineRoyalPurple, cameraCineSteelBlue, cameraCineMidnightSun, cameraRetroSeventies, cameraRetroNewspaper, cameraRetroSeaside, cameraRetroFadedDenim, cameraFilmEktar, cameraFilmCinestill, cameraFilmDeltaMono, cameraFilmSlideChrome, cameraGlowCherry, cameraGlowLime, cameraGlowIce, cameraGlowEmber, cameraCyberPurpleRain, cameraCyberInfrared, cameraCyberArcade, cameraGlowRainbowSheen, cameraBeautyGoldenVeil, cameraBeautySunkissed, cameraCelebrationFireworks, cameraCelebrationBalloons, cameraCelebrationGoldConfetti, cameraColorBoost, cameraColorMuted, cameraColorVividPop, cameraColorMonoCool, cameraColorWarmSoft, cameraPortraitSoftFocus, cameraPortraitContour, cameraGlowSunsetHaze, cameraGlowForestMist, cameraLensGlassesClassic, cameraLensCrownGold, cameraLensDogEars, cameraLensBlushGlow, cameraLensSunglassesAviator, cameraLensSparkles, cameraLensHeartsFloat, cameraLensAngelHalo, cameraLensNeonCrown, cameraLensCatEars, cameraLensBunnyEars, cameraLensRoundShades, cameraLensHeartShades, cameraLensStarEyes, cameraLensMonocle, cameraLensFlowerCrown, cameraLensTiara, cameraLensWizardHat, cameraLensHeadphones, cameraLensDevilHorns, cameraLensRainbowArc, cameraLensButterflies, cameraLensFreckles, cameraLensMustache, cameraLensLipGloss, cameraLensClownNose, cameraLensPiratePatch, cameraLensSnowDrift, cameraLensMusicNotes, cameraLensStarCrown, documentScan

}
