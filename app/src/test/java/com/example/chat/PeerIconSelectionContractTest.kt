package com.example.chat

import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.settings.universal.UniversalIconsLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Icon ids keep their order, because per-icon choices are saved by name. Pack choices are in IconPackContractTest. */
class PeerIconSelectionContractTest {

    /** Check 10: real catalog/filter/preview IDs remain mapped to canonical semantic IDs,
     *  and the catalog order stays exactly the Dart port's. */
    @Test
    fun catalogFilterAndPreviewUseCanonicalIds() {
        // Categories, exact order (Dart _categories).
        assertEquals(
            listOf("All", "Navigation", "Messaging", "Calls", "Camera", "Status", "Settings"),
            UniversalIconsLogic.categories,
        )
        // Core contact strip: 14 canonical IDs, exact order (Dart _coreContactIcons).
        assertEquals(14, UniversalIconsLogic.coreContactIcons.size)
        assertEquals(ChatyIconId.search, UniversalIconsLogic.coreContactIcons.first())
        assertEquals(ChatyIconId.messageCheckDouble, UniversalIconsLogic.coreContactIcons.last())
        // Every catalog entry is a canonical ChatyIconId (compile-time typed, verified here too).
        for (id in UniversalIconsLogic.coreContactIcons) {
            assertTrue(ChatyIconId.entries.contains(id))
        }
        assertEquals(6, UniversalIconsLogic.categorizedIcons.size)
        for ((category, ids) in UniversalIconsLogic.categorizedIcons) {
            assertTrue("category '$category' must be listed in categories", category in UniversalIconsLogic.categories)
            assertTrue(ids.isNotEmpty())
            for (id in ids) assertTrue(ChatyIconId.entries.contains(id))
        }
        // 'All' and unknown categories expose every canonical ID.
        assertEquals(ChatyIconId.entries, UniversalIconsLogic.filteredIcons("All", ""))
        assertEquals(ChatyIconId.entries, UniversalIconsLogic.filteredIcons("Unknown Category", ""))
        // Category-scoped filtering returns only canonical members of that category.
        val camera = UniversalIconsLogic.filteredIcons("Camera", "camera")
        assertTrue(camera.isNotEmpty())
        assertTrue(UniversalIconsLogic.categorizedIcons["Camera"]!!.containsAll(camera))
        // Preview sizes remain the Dart 20/26 pair.
        assertEquals(20f, UniversalIconsLogic.previewSize(true), 0.0f)
        assertEquals(26f, UniversalIconsLogic.previewSize(false), 0.0f)
        // Display names remain the camelCase-split, capitalized Dart format.
        assertEquals("Chats", UniversalIconsLogic.iconDisplayName(ChatyIconId.chats))
        assertEquals("Message Check Double", UniversalIconsLogic.iconDisplayName(ChatyIconId.messageCheckDouble))
    }

    /** New icon ids append after musicNote without disturbing existing ids, and every
     *  id keeps its place. */
    @Test
    fun newIdsAppendInOrderAndSavedPacksStaySelectable() {
        assertEquals(
            listOf("mail", "eye", "eyeOff", "workspace", "info"),
            ChatyIconId.entries.take(82).takeLast(5).map { it.name },
        )
        // Previous 266 count omitted the 15 already-appended roles and new callPrivacy.
        // Previous count 282 preceded five explicit settings purposes.
        // Previous count 287 preceded 130 explicit camera purposes.
        // Previous count 417 preceded the separate document-scan purpose.
        assertEquals(418, ChatyIconId.entries.size)
        assertEquals(listOf("chats", "updates", "calls", "profile", "tasks", "groups", "desktop", "more", "moreOptions", "search", "settings", "close", "check", "tune", "chevronRight", "back", "send", "emoji", "attachment", "attachmentPlus", "microphone", "microphoneOff", "pin", "unpin", "archive", "lock", "unlock", "mute", "unmute", "favourite", "favouriteFilled", "delete", "reply", "forward", "edit", "copy", "share", "camera", "cameraFlip", "cameraShutter", "cameraFlashOn", "cameraFlashOff", "gallery", "callAudio", "callVideo", "callVideoOff", "callEnd", "cameraSwitch", "screenShare", "screenShareStop", "speaker", "earpiece", "signal", "messageCheckSingle", "messageCheckDouble", "messageClock", "pictureInPicture", "autoAwesome", "fullscreen", "fullscreenExit", "openInNew", "clear", "addTask", "editOutline", "videoCam", "voiceCall", "logout", "deleteOutline", "schedule", "scheduleSend", "sync", "checkSingle", "checkDouble", "errorOutline", "pause", "playArrow", "musicNote", "mail", "eye", "eyeOff", "workspace", "info"), ChatyIconId.entries.take(82).map { it.name })
        assertEquals(listOf("star", "starFilled", "report", "block", "selectAll", "rotateRight", "rotateLeft", "reset", "add", "wallpaper", "palette", "markRead", "markUnread", "unarchive", "ghost", "translate"), ChatyIconId.entries.drop(82).take(16).map { it.name })
        assertEquals(listOf("home", "shield", "fingerprint", "atSign", "chevronDown", "chevronUp", "textFormat", "paint", "dialpad", "personAdd", "layout", "storage", "wifi", "permissions", "backup", "clean", "widgets", "touch", "qrCode", "link", "history", "calendar", "folder", "document"), ChatyIconId.entries.drop(98).take(24).map { it.name })
        assertEquals(listOf("notifications", "notificationsOff", "checkCircle", "addCircle", "minusCircle", "groupAdd", "replyAll", "key", "menu", "grid", "list", "location", "download", "upload", "quote", "poll", "refresh", "notificationDot", "personSearch", "contacts", "clipboard", "crop", "filter", "speed"), ChatyIconId.entries.drop(122).take(24).map { it.name })
        assertEquals(listOf("stories", "waveform", "layers", "alignTop", "freeze", "style", "deleteSweep", "checklist", "searchOff", "mediaError", "badge", "deviceLock", "keyboard", "timer", "personOff", "playCircle", "sidebar", "pattern", "password", "paintFill", "cloudOff", "cast", "sun", "moon"), ChatyIconId.entries.drop(146).take(24).map { it.name })
        assertEquals(listOf("arrowUp", "arrowRight", "minus", "locate", "restore", "undo", "help", "warning", "cut", "pinCode", "organization", "organizationAdd", "personRemove", "keyOff", "syncProblem", "mediaLibrary", "devices", "cloudDownload", "entry", "profileCard", "contactLabel", "forwardInbox", "dock", "bubbleChart"), ChatyIconId.entries.drop(170).take(24).map { it.name })
        assertEquals(listOf("premium", "bolt", "backspace", "campaign", "speakerGroup", "ringVolume", "robot", "mosaic", "gif", "carousel", "hd", "subtitles", "toggle", "radial", "extension", "screenshot", "cube", "brain", "corner", "online", "layersOff", "community", "science", "mapPin"), ChatyIconId.entries.drop(194).take(24).map { it.name })
        assertEquals(listOf("shuffle", "repeat", "repeatOne", "replayTen", "forwardTen", "fit", "aspectRatio", "videoLibrary", "photoAdd", "fileOpen", "fileUpload", "headphones", "headset", "bluetooth", "usb", "ethernet", "wifiOff", "cloudCheck", "cloudSync", "language", "swipe", "callIncoming", "callOutgoing", "callMissed"), ChatyIconId.entries.drop(218).take(24).map { it.name })
        assertEquals(listOf("shieldMoon", "diamond", "animation", "numberOne", "verified", "medal", "lightbulb", "angleRoute", "airplane", "inbox", "calendarOff", "manageSearch", "moveDown", "alignBottom", "addBox", "alarm", "alarmAdd", "fileRules", "kanban", "note", "lockReset", "phone", "tv", "navigation"), ChatyIconId.entries.drop(242).take(24).map { it.name })
        assertEquals(listOf("reactionAdd", "presenceDot", "rupee", "symbols", "hourglass", "paw", "food", "radioOn", "radioOff", "sportsBall", "callDataSaver", "channelOff", "voicemail", "onlineRing", "fabChat", "callPrivacy"), ChatyIconId.entries.drop(266).take(16).map { it.name })
        assertEquals(listOf("appearancePreview", "conversationActionBar", "conversationFontSize", "profileWallpaper", "proximitySensor"), ChatyIconId.entries.drop(282).take(5).map { it.name })
        assertEquals(listOf("cameraNone", "cameraFaceDogFilter", "cameraBeautySoftSmooth", "cameraBeautyPorcelain", "cameraBeautyWarmBlush", "cameraBeautyRadiant", "cameraBeautyGoldenHour", "cameraBeautyIvory", "cameraBeautyDewy", "cameraBeautySunsetGlow", "cameraBeautyCleanLook", "cameraBeautyPeachy", "cameraCineTealOrange", "cameraCineNoir", "cameraCineHollywood", "cameraCineDystopia", "cameraCineMoodyBlue", "cameraCineMatrixGreen", "cameraCineWarmVintage", "cameraCineColdThriller", "cameraCineSepiaDrama", "cameraCineBlockbuster", "cameraCineIndiePastel", "cameraCineDesertDune", "cameraRetroVhsTape", "cameraRetroPolaroid600", "cameraRetroKodakPortra", "cameraRetroFujiVelvia", "cameraRetroSuper8", "cameraRetroMonochromeHighContrast", "cameraRetroCyanotype", "cameraRetroVaporwave80s", "cameraRetroDuotoneMagenta", "cameraRetroKodachrome", "cameraRetroLomoVignette", "cameraRetroBleachBypass", "cameraRetroCrossProcess", "cameraRetroSilverGelatin", "cameraRetroWarmAmber", "cameraCyberNeonGlow", "cameraCyberLaserCyan", "cameraCyberGlitchFlux", "cameraCyberHoloGrid", "cameraCyberSynthwave", "cameraCyberEmeraldCore", "cameraCyberSolarFlare", "cameraCyberAuroraBorealis", "cameraCyberPlasmaPink", "cameraCyberDeepVoid", "cameraFaceSparkles", "cameraFaceHeartsFloat", "cameraFacePartyConfetti", "cameraFaceNeonCrown", "cameraFaceComicSketch", "cameraFacePixelRetro", "cameraFaceAngelHalo", "cameraFaceSunglassesAviator", "cameraBgPortraitBlur", "cameraBgVirtualOffice", "cameraBgGradientStudio", "cameraBeautyRoseGlow", "cameraBeautySilk", "cameraBeautyBronze", "cameraBeautyPearl", "cameraBeautyVelvet", "cameraBeautyHoney", "cameraCineEmeraldCity", "cameraCineRoyalPurple", "cameraCineSteelBlue", "cameraCineMidnightSun", "cameraRetroSeventies", "cameraRetroNewspaper", "cameraRetroSeaside", "cameraRetroFadedDenim", "cameraFilmEktar", "cameraFilmCinestill", "cameraFilmDeltaMono", "cameraFilmSlideChrome", "cameraGlowCherry", "cameraGlowLime", "cameraGlowIce", "cameraGlowEmber", "cameraCyberPurpleRain", "cameraCyberInfrared", "cameraCyberArcade", "cameraGlowRainbowSheen", "cameraBeautyGoldenVeil", "cameraBeautySunkissed", "cameraCelebrationFireworks", "cameraCelebrationBalloons", "cameraCelebrationGoldConfetti", "cameraColorBoost", "cameraColorMuted", "cameraColorVividPop", "cameraColorMonoCool", "cameraColorWarmSoft", "cameraPortraitSoftFocus", "cameraPortraitContour", "cameraGlowSunsetHaze", "cameraGlowForestMist", "cameraLensGlassesClassic", "cameraLensCrownGold", "cameraLensDogEars", "cameraLensBlushGlow", "cameraLensSunglassesAviator", "cameraLensSparkles", "cameraLensHeartsFloat", "cameraLensAngelHalo", "cameraLensNeonCrown", "cameraLensCatEars", "cameraLensBunnyEars", "cameraLensRoundShades", "cameraLensHeartShades", "cameraLensStarEyes", "cameraLensMonocle", "cameraLensFlowerCrown", "cameraLensTiara", "cameraLensWizardHat", "cameraLensHeadphones", "cameraLensDevilHorns", "cameraLensRainbowArc", "cameraLensButterflies", "cameraLensFreckles", "cameraLensMustache", "cameraLensLipGloss", "cameraLensClownNose", "cameraLensPiratePatch", "cameraLensSnowDrift", "cameraLensMusicNotes", "cameraLensStarCrown"), ChatyIconId.entries.drop(287).take(130).map { it.name })
        assertEquals(listOf("documentScan"), ChatyIconId.entries.drop(417).map { it.name })
    }
}
