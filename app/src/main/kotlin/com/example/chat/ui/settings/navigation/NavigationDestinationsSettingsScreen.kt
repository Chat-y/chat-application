package com.example.chat.ui.settings.navigation

import com.example.chat.ui.kit.chatyPredictiveBack

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.CircularProgressIndicator
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.templates.ChatyNavigationDestinationIds
import com.example.chat.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

/** Port of navigation_destinations_settings_screen.dart (api branch anchor
 *  3bee780): choose up to 4 primary navigation destinations; the rest stay
 *  under More. No route is deleted. Save/reset go through TemplateController
 *  (owner wires [onSave]/[onReset] to setNavigationDestinations /
 *  resetNavigationDestinations with the shared TemplateRuntime); errors
 *  surface with Dart's 'Bad state: ' prefix stripped.
 *
 *  [onSaved] mirrors the Dart Navigator.pop after the saved snackbar; the
 *  caller shows 'Navigation destinations saved.' at app level and pops. */
@Composable
fun NavigationDestinationsSettingsScreen(
    initialPrimary: List<String>,
    initialOverflow: List<String>,
    onSave: suspend (primary: List<String>, overflow: List<String>) -> Unit,
    onReset: suspend () -> Pair<List<String>, List<String>>,
    onSaved: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // SET-R1-008/R2-001: reconcile once, and re-seed when the inputs change.
    val reconciledInitial = remember(initialPrimary, initialOverflow) {
        NavigationDestinationsLogic.reconcile(initialPrimary, initialOverflow) { android.util.Log.d("NavDestinations", it) }
    }
    var primary by remember(reconciledInitial) { mutableStateOf<List<String>>(reconciledInitial.first.toList()) }
    var overflow by remember(reconciledInitial) { mutableStateOf<List<String>>(reconciledInitial.second.toList()) }
    // SET-R1-010: unsaved-changes guard
    val dirty = primary != reconciledInitial.first || overflow != reconciledInitial.second
    var confirm by remember { mutableStateOf("") }   // "", "discard", "reset"

    var saving by remember { mutableStateOf(false) }

    fun requestBack() {
        if (saving) return
        if (dirty) confirm = "discard" else onBack()
    }
    // Match toolbar Back and system/predictive Back. Previously only the toolbar
    // checked dirty state, so a gesture could discard unsaved destination edits.
    val predictiveBack = com.example.chat.ui.kit.rememberChatyBackPresentation(Unit)
    // Previous registration retained inactive: androidx.activity.compose.BackHandler { requestBack() }
    com.example.chat.ui.kit.ChatyPredictiveBackHandler(presentation = predictiveBack) { requestBack() }

    // SET-R1-023: canned copy, no raw backend text in the UI
    fun errorText(error: Throwable): String = "Could not save. Try again."


    fun save() {
        if (saving) return
        saving = true
        scope.launch {
            try {
                onSave(primary.toList(), overflow.toList())
                saving = false
                onSaved()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                saving = false
                throw cancelled
            } catch (error: Exception) {
                saving = false
                snackbar.showSnackbar(errorText(error))
            }
        }
    }

    fun reset() {
        if (saving) return
        saving = true
        scope.launch {
            try {
                val (p, o) = onReset()
                val reconciled = NavigationDestinationsLogic.reconcile(p, o)
                primary = reconciled.first
                overflow = reconciled.second
                saving = false
                snackbar.showSnackbar("Destination order reset to the active template.")
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                saving = false
                throw cancelled
            } catch (error: Exception) {
                saving = false
                snackbar.showSnackbar(errorText(error))
            }
        }
    }

    Scaffold(
        modifier = Modifier.chatyPredictiveBack(predictiveBack, enabled = !saving),
        containerColor = colors.background,
        snackbarHost = { com.example.chat.ui.kit.ChatyNoticeHost(snackbar) },
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    // SET-R1-037: keep controls out of the status bar (edge-to-edge)
                    .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.safeDrawing.only(androidx.compose.foundation.layout.WindowInsetsSides.Top))
                    // SET-R1-044: announce the screen
                    .semantics { paneTitle = "Navigation destinations" }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Previous toolbar-only guard: if (dirty) confirm = "discard" else onBack()
                IconButton(onClick = { requestBack() }, enabled = !saving) {
                    com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.back, semanticLabel = "Back", color = colors.foreground)
                }
                Text(
                    "Navigation destinations",
                    color = colors.foreground,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                // Previous stock text action:
                // TextButton(onClick = { confirm = "reset" }, enabled = !saving, modifier = Modifier.height(48.dp)) {
                //                     Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_main_reset), color = colors.primary) // was: "Reset"
                //                 }
                com.example.chat.ui.kit.ChatyTextButton(
                    label = androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_main_reset),
                    onClick = { confirm = "reset" },
                    enabled = !saving,
                    modifier = Modifier.height(48.dp),
                    color = colors.primary,
                )
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = { save() }, enabled = !saving) {
                    if (saving) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = colors.primary, modifier = Modifier.size(18.dp))
                    } else {
                        // SET-R3-034: visible text next to the icon so Save never depends on the icon label
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.check, semanticLabel = "Save navigation destinations", color = colors.foreground)
                            Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_navdest_save), color = colors.foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) // was: "Save"
                        }
                    }
                }
            }
        },
    ) { padding ->
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            if (maxWidth >= 760.dp) {
                Row(Modifier.fillMaxSize()) {
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, top = 18.dp, end = 10.dp, bottom = 28.dp),
                    ) {
                        DestinationSection(
                            title = "Primary navigation",
                            subtitle = "Up to ${NavigationDestinationsLogic.MAX_PRIMARY} frequently used destinations",
                            ids = primary,
                            isPrimary = true,
                            primaryCount = primary.size,
                            enabled = !saving,
                            onMove = { id ->
                                val p = primary.toMutableList()
                                val o = overflow.toMutableList()
                                NavigationDestinationsLogic.moveToOverflow(p, o, id)
                                primary = p; overflow = o
                            },
                            onReorder = { index, delta ->
                                val p = primary.toMutableList()
                                NavigationDestinationsLogic.reorder(p, index, delta)
                                primary = p
                            },
                        )
                    }
                    Box(Modifier.fillMaxHeight().width(1.dp).background(colors.border))
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 10.dp, top = 18.dp, end = 20.dp, bottom = 28.dp),
                    ) {
                        DestinationSection(
                            title = "More menu",
                            subtitle = "All remaining screens stay available here",
                            ids = overflow,
                            isPrimary = false,
                            primaryCount = primary.size,
                            enabled = !saving,
                            onMove = { id ->
                                val p = primary.toMutableList()
                                val o = overflow.toMutableList()
                                NavigationDestinationsLogic.moveToPrimary(p, o, id)
                                primary = p; overflow = o
                            },
                            onReorder = { index, delta ->
                                val o = overflow.toMutableList()
                                NavigationDestinationsLogic.reorder(o, index, delta)
                                overflow = o
                            },
                        )
                        // SET-R2-043: same tip in the two-pane layout
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Tip: keep your most-used screens in Primary. Every destination remains available either here or under More.",
                            color = colors.foregroundSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 28.dp),
                ) {
                    DestinationSection(
                        title = "Primary navigation",
                        subtitle = "Up to ${NavigationDestinationsLogic.MAX_PRIMARY} frequently used destinations",
                        ids = primary,
                        isPrimary = true,
                        primaryCount = primary.size,
                            enabled = !saving,
                        onMove = { id ->
                            val p = primary.toMutableList()
                            val o = overflow.toMutableList()
                            NavigationDestinationsLogic.moveToOverflow(p, o, id)
                            primary = p; overflow = o
                        },
                        onReorder = { index, delta ->
                            val p = primary.toMutableList()
                            NavigationDestinationsLogic.reorder(p, index, delta)
                            primary = p
                        },
                    )
                    Spacer(Modifier.height(18.dp))
                    DestinationSection(
                        title = "More menu",
                        subtitle = "All remaining screens stay available here",
                        ids = overflow,
                        isPrimary = false,
                        primaryCount = primary.size,
                            enabled = !saving,
                        onMove = { id ->
                            val p = primary.toMutableList()
                            val o = overflow.toMutableList()
                            NavigationDestinationsLogic.moveToPrimary(p, o, id)
                            primary = p; overflow = o
                        },
                        onReorder = { index, delta ->
                            val o = overflow.toMutableList()
                            NavigationDestinationsLogic.reorder(o, index, delta)
                            overflow = o
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Tip: keep your most-used screens in Primary. Every destination remains available either here or under More.",
                        color = colors.foregroundSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
        }
    }

    if (confirm == "discard") {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirm = "" },
            title = { Text("Discard changes?") },
            text = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_navdest_your_destination_order_has_not_been_save)) }, // was: "Your destination order has not been saved."
            dismissButton = { // Previous stock text action:
            // TextButton(onClick = { confirm = "" }) { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_navdest_keep_editing)) }
            com.example.chat.ui.kit.ChatyTextButton(
                label = androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_navdest_keep_editing),
                onClick = { confirm = "" },
            ) }, // was: "Keep editing"
            confirmButton = { // Previous stock text action:
            // TextButton(onClick = { confirm = ""; onBack() }) { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_navdest_discard)) }
            com.example.chat.ui.kit.ChatyTextButton(
                label = androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_navdest_discard),
                onClick = { confirm = ""; onBack() },
            ) }, // was: "Discard"
        )
    }
    if (confirm == "reset") {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirm = "" },
            title = { Text("Reset to template order?") },
            text = { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_navdest_the_destination_order_returns_to_the_act)) }, // was: "The destination order returns to the active template."
            dismissButton = { // Previous stock text action:
            // TextButton(onClick = { confirm = "" }) { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_main_cancel)) }
            com.example.chat.ui.kit.ChatyTextButton(
                label = androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_main_cancel),
                onClick = { confirm = "" },
            ) }, // was: "Cancel"
            confirmButton = { // Previous stock text action:
            // TextButton(onClick = { confirm = ""; reset() }) { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_main_reset)) }
            com.example.chat.ui.kit.ChatyTextButton(
                label = androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_main_reset),
                onClick = { confirm = ""; reset() },
            ) }, // was: "Reset"
        )
    }
}

@Composable
private fun DestinationSection(
    title: String,
    subtitle: String,
    ids: List<String>,
    isPrimary: Boolean,
    primaryCount: Int,
    enabled: Boolean,
    onMove: (String) -> Unit,
    onReorder: (index: Int, delta: Int) -> Unit,
) {
    val colors = LocalAppColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(20.dp))
            .border(1.dp, colors.borderSubtle, RoundedCornerShape(20.dp))
            .padding(12.dp),
    ) {
        Row(Modifier.padding(start = 4.dp, top = 2.dp, end = 4.dp, bottom = 10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, color = colors.foreground, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = colors.foregroundSecondary, fontSize = 12.sp)
            }
            if (isPrimary) {
                Text(
                    "${ids.size}/${NavigationDestinationsLogic.MAX_PRIMARY}",
                    color = colors.primary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                )
            }
        }
        if (ids.isEmpty()) {
            Text(
                "No destinations in this group.",
                color = colors.foregroundSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(16.dp),
            )
        }
        // SET-R1-009: index arithmetic over visible rows only; map back to the real list on reorder.
        val visibleIds = ids.filter { NavigationDestinationsLogic.isRowVisible(it) }
        visibleIds.forEachIndexed { vIndex, id ->
            if (vIndex > 0) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.borderSubtle))
            }
            DestinationRow(
                id = id,
                index = vIndex,
                count = visibleIds.size,
                isPrimary = isPrimary,
                primaryCount = primaryCount,
                enabled = enabled,
                onMove = { onMove(id) },
                onReorder = { i, delta ->
                    val from = ids.indexOf(visibleIds[i])
                    val target = visibleIds.getOrNull(i + delta)
                    if (from >= 0 && target != null) onReorder(from, ids.indexOf(target) - from)
                },
            )
        }
    }
}

@Composable
private fun DestinationRow(
    id: String,
    index: Int,
    count: Int,
    isPrimary: Boolean,
    primaryCount: Int,
    enabled: Boolean,
    onMove: () -> Unit,
    onReorder: (index: Int, delta: Int) -> Unit,
) {
    val colors = LocalAppColors.current
    val title = NavigationDestinationsLogic.labels[id] ?: return
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 2.dp).semantics {
        stateDescription = "${index + 1} of $count"
        // SET-R5-034: reorder via TalkBack/switch-access actions, no per-button focus stops
        val canMove = enabled && (if (isPrimary) primaryCount > 1 else primaryCount < NavigationDestinationsLogic.MAX_PRIMARY)
        customActions = listOfNotNull(
            if (enabled && index != 0) CustomAccessibilityAction("Move up") { onReorder(index, -1); true } else null,
            if (enabled && index != count - 1) CustomAccessibilityAction("Move down") { onReorder(index, 1); true } else null,
            if (canMove) CustomAccessibilityAction(if (isPrimary) "Move to More" else "Make primary") { onMove(); true } else null,
        )
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(38.dp)
                    .background(colors.primary.copy(alpha = 0.10f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(destinationIcon(id), contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(
                title,
                color = colors.foreground,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
        ) {
            IconButton(onClick = { onReorder(index, -1) }, enabled = enabled && index != 0, modifier = Modifier.size(48.dp)) {

//Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move up", tint = colors.foreground)
                com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.arrowUp, Icons.Rounded.KeyboardArrowUp, contentDescription = "Move up", tint = colors.foreground)
            }
            IconButton(
                onClick = { onReorder(index, 1) },
                enabled = enabled && index != count - 1,
                modifier = Modifier.size(48.dp),
            ) {

//Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move down", tint = colors.foreground)
                com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.moveDown, Icons.Rounded.KeyboardArrowDown, contentDescription = "Move down", tint = colors.foreground)
            }
            // Freeze edits while save/reset owns the submitted destination snapshot.
            val moveEnabled = enabled && (if (isPrimary) primaryCount > 1 else primaryCount < NavigationDestinationsLogic.MAX_PRIMARY)
            TextButton(
                onClick = onMove,
                enabled = moveEnabled,
                // SET-R4-034: say why a disabled button is disabled
                modifier = Modifier.semantics {
                    if (enabled && !moveEnabled) stateDescription = if (isPrimary) "At least one primary destination is required" else "Primary navigation is full"
                },
            ) {
                Icon(
                    if (isPrimary) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (if (isPrimary) primaryCount > 1 else primaryCount < NavigationDestinationsLogic.MAX_PRIMARY) colors.primary else colors.foregroundTertiary,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (isPrimary) "Move to More" else "Make primary",
                    color = if (if (isPrimary) primaryCount > 1 else primaryCount < NavigationDestinationsLogic.MAX_PRIMARY) colors.primary else colors.foregroundTertiary,
                )
                // SET-R1-056: say why the button is disabled, at the point of failure
                if (enabled && !isPrimary && !moveEnabled) {
                    Spacer(Modifier.width(6.dp))
                    Text("Primary is full", color = colors.foregroundTertiary, fontSize = 12.sp)
                }
            }
        }
    }
}

private fun destinationIcon(id: String): ImageVector = when (id) {
    ChatyNavigationDestinationIds.chats -> Icons.Outlined.ChatBubbleOutline
    ChatyNavigationDestinationIds.groups -> Icons.Outlined.Groups
    ChatyNavigationDestinationIds.updates -> Icons.Outlined.AutoAwesome
    ChatyNavigationDestinationIds.tasks -> Icons.Outlined.Checklist
    ChatyNavigationDestinationIds.calls -> Icons.Outlined.Call
    ChatyNavigationDestinationIds.settings -> Icons.Outlined.Settings
    else -> Icons.Outlined.Devices
}

// Complete original-line retention for review (inactive).
            //             dismissButton = { TextButton(onClick = { confirm = "" }) { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_navdest_keep_editing)) } }, // was: "Keep editing"
            //             confirmButton = { TextButton(onClick = { confirm = ""; onBack() }) { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_navdest_discard)) } }, // was: "Discard"
            //             dismissButton = { TextButton(onClick = { confirm = "" }) { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_main_cancel)) } }, // was: "Cancel"
            //             confirmButton = { TextButton(onClick = { confirm = ""; reset() }) { Text(androidx.compose.ui.res.stringResource(com.example.chat.R.string.settings_main_reset)) } }, // was: "Reset"
