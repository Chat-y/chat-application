package com.example.chat

import com.example.chat.ui.icons.ChatyAssetIcons
import com.example.chat.ui.icons.ChatyCameraPurposeArtwork
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.icons.ChatyIconLicenses
import com.example.chat.ui.icons.ChatyIconThemeId
import com.example.chat.domain.models.UniversalPreferences
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconPackContractTest {
    private val main = listOf(File("src/main"), File("app/src/main")).first { File(it, "res/drawable").isDirectory }
    private val navigation = setOf(
        ChatyIconId.chats, ChatyIconId.updates, ChatyIconId.calls, ChatyIconId.profile, ChatyIconId.tasks,
        ChatyIconId.groups, ChatyIconId.desktop, ChatyIconId.more, ChatyIconId.settings,
    )

    @Test fun `there are ten packs and the default comes first`() {
        assertEquals(10, ChatyIconThemeId.entries.size)
        assertEquals(ChatyIconThemeId.original, ChatyIconThemeId.entries.first())
        assertEquals(UniversalPreferences().iconTheme, ChatyIconThemeId.original.storedId)
    }

    @Test fun `every pack is found again by what it saves, its name and its title`() {
        for (pack in ChatyIconThemeId.entries) for (saved in listOf(pack.storedId, pack.name, pack.title))
            assertEquals(saved, pack, ChatyIconThemeId.fromString(saved))
        assertEquals(10, ChatyIconThemeId.entries.map { it.storedId }.toSet().size)
    }

    @Test fun `choices saved by earlier versions still give a pack`() {
        val expected = mapOf(
            "Hugeicons Free" to ChatyIconThemeId.original, "hugeiconsFree" to ChatyIconThemeId.original,
            "Chaty Sigil" to ChatyIconThemeId.original, "Chaty Orbit" to ChatyIconThemeId.original,
            "Majesticons Line" to ChatyIconThemeId.cleanOutline, "majesticonsSolid" to ChatyIconThemeId.roundedSolid,
            "Pikaicons Stroke" to ChatyIconThemeId.cleanOutline, "Pikaicons Solid" to ChatyIconThemeId.roundedSolid,
            "Phosphor Regular" to ChatyIconThemeId.airyLine, "Precision Contour" to ChatyIconThemeId.fineLine,
            "Monolithic Cutout" to ChatyIconThemeId.roundedSolid, "Origami Geometry" to ChatyIconThemeId.fineLine,
            "Organic Motion" to ChatyIconThemeId.airyLine, "Pixel Precision" to ChatyIconThemeId.roundedSolid,
            "Technical Blueprint" to ChatyIconThemeId.fineLine, "Sculpted Volume" to ChatyIconThemeId.liquidGlass,
            "Expressive Ink" to ChatyIconThemeId.boldRound, "Signal Language" to ChatyIconThemeId.evenOutline,
            "signal-language" to ChatyIconThemeId.evenOutline, "softGeometry" to ChatyIconThemeId.roundedSolid,
            "Rounded solid, WhatsApp-inspired" to ChatyIconThemeId.roundedSolid, "Clean outline, Instagram-inspired" to ChatyIconThemeId.cleanOutline,
            "Light line, Telegram-inspired" to ChatyIconThemeId.airyLine, "Compact outline, Signal-inspired" to ChatyIconThemeId.evenOutline,
            "twoTone" to ChatyIconThemeId.liquidGlass, "Two-tone" to ChatyIconThemeId.liquidGlass, "Fine line" to ChatyIconThemeId.fineLine,
            "sharpSolid" to ChatyIconThemeId.roundedSolid, "Sharp solid" to ChatyIconThemeId.roundedSolid,
            "Bold round" to ChatyIconThemeId.boldRound, "technical" to ChatyIconThemeId.fineLine,
        )
        for ((saved, pack) in expected) assertEquals(saved, pack, ChatyIconThemeId.fromString(saved))
        for (unknown in listOf(null, "", "   ", "no-such-pack")) assertEquals(ChatyIconThemeId.original, ChatyIconThemeId.fromString(unknown))
    }

    @Test fun `navigation icons have a different selected drawing in every pack`() {
        assertEquals(navigation, ChatyAssetIcons.selectableIcons)
        for (pack in ChatyIconThemeId.entries) for (icon in navigation)
            assertNotEquals("$pack/$icon", ChatyAssetIcons.drawable(pack, icon), ChatyAssetIcons.drawable(pack, icon, selected = true))
        assertEquals(ChatyAssetIcons.drawable(ChatyIconThemeId.fineLine, ChatyIconId.lock),
            ChatyAssetIcons.drawable(ChatyIconThemeId.fineLine, ChatyIconId.lock, selected = true))
    }

    @Test fun `packs only borrow the listed icons and only from the default pack`() {
        assertTrue(ChatyAssetIcons.missing(ChatyIconThemeId.original).isEmpty())
        val allowed = setOf(ChatyIconId.presenceDot, ChatyIconId.ghost)
        for (pack in ChatyIconThemeId.entries) {
            val missing = ChatyAssetIcons.missing(pack)
            assertTrue("$pack borrows $missing", allowed.containsAll(missing))
            for (icon in missing) assertEquals(ChatyAssetIcons.drawable(ChatyIconThemeId.original, icon), ChatyAssetIcons.drawable(pack, icon))
            for (icon in ChatyIconId.entries) ChatyAssetIcons.drawable(pack, icon)
        }
        for (icon in ChatyCameraPurposeArtwork.ids)
            assertEquals(1, ChatyIconThemeId.entries.map { ChatyAssetIcons.drawable(it, icon) }.toSet().size)
    }

    @Test fun `different actions look different in every pack`() {
        val actions = listOf(
            ChatyIconId.home, ChatyIconId.chats, ChatyIconId.calls, ChatyIconId.tasks, ChatyIconId.settings, ChatyIconId.search,
            ChatyIconId.shield, ChatyIconId.lock, ChatyIconId.profile, ChatyIconId.notifications, ChatyIconId.palette, ChatyIconId.dock,
            ChatyIconId.science, ChatyIconId.ghost, ChatyIconId.airplane, ChatyIconId.freeze, ChatyIconId.camera, ChatyIconId.microphone,
            ChatyIconId.attachment, ChatyIconId.gallery, ChatyIconId.document, ChatyIconId.location, ChatyIconId.contacts, ChatyIconId.reply,
            ChatyIconId.forward, ChatyIconId.edit, ChatyIconId.delete, ChatyIconId.pin, ChatyIconId.archive, ChatyIconId.mute,
            ChatyIconId.block, ChatyIconId.report, ChatyIconId.logout, ChatyIconId.help, ChatyIconId.info,
        )
        for (pack in ChatyIconThemeId.entries) {
            val shared = actions.groupBy { ChatyAssetIcons.drawable(pack, it) }.values.filter { it.size > 1 }
            assertTrue("$pack reuses a drawing for $shared", shared.isEmpty())
        }
    }

    @Test fun `two packs never share a drawing`() {
        val source = File(main, "kotlin/com/example/chat/ui/icons/ChatyPackGlyphs.kt").readText()
        val packs = source.split("internal object ").drop(1).map { Regex("R\\.drawable\\.(\\w+)").findAll(it).map { m -> m.groupValues[1] }.toSet() }
        assertEquals(10, packs.size)
        for (i in packs.indices) for (j in i + 1 until packs.size) assertTrue((packs[i] intersect packs[j]).isEmpty())
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        for (name in packs.flatten()) {
            val file = File(main, "res/drawable/$name.xml")
            assertTrue(name, file.isFile)
            val paths = builder.parse(file).getElementsByTagName("path")
            assertTrue(name, paths.length > 0)
            for (i in 0 until paths.length) assertFalse(name, paths.item(i).attributes.getNamedItem("android:pathData").nodeValue.isBlank())
        }
    }

    @Test fun `licences are bundled and listed in the app`() {
        assertEquals(8, ChatyIconLicenses.entries.size)
        for (name in listOf("hugeicons", "mingcute", "tabler", "phosphor", "fluent", "lucide", "material-symbols", "ionicons"))
            assertTrue(name, File(main, "assets/icon-packs/licenses/LICENSE-$name.txt").length() > 500)
        assertTrue(File(main, "kotlin/com/example/chat/ui/settings/ChatyLicenseData.kt").readText().contains("ChatyIconLicenses.entries"))
        val manifest = File(main, "assets/icon-packs/manifest.json").readText()
        for (pack in ChatyIconThemeId.entries) assertTrue(pack.name, manifest.contains("\"${pack.name}\""))
    }

    @Test fun `the launch screen and the first app frame use the same mark`() {
        val theme = File(main, "res/values-v31/launch_theme.xml").readText()
        val window = File(main, "res/drawable/chaty_launch_window.xml").readText()
        val splash = File(main, "kotlin/com/example/chat/ui/auth/SplashScreen.kt").readText()
        assertTrue(theme.contains("windowSplashScreenAnimatedIcon\">@drawable/chaty_launch_mark"))
        assertTrue(window.contains("android:width=\"288dp\""))
        assertTrue(splash.contains("R.drawable.chaty_launch_mark") && splash.contains("requiredSize(288.dp)"))
        assertTrue(splash.contains("R.color.chaty_launch_background"))
        assertFalse(splash.contains("ChatyIcon("))
        assertFalse(splash.contains("delay("))
    }
}
