package com.example.chat.ui.tasks

import com.example.chat.ui.kit.chatyBudReveal
import androidx.compose.foundation.selection.selectableGroup

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import com.example.chat.ui.icons.ChatyPackAwareIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.domain.models.ChatTask
import com.example.chat.domain.models.Conversation
import com.example.chat.domain.models.TaskPriority
import com.example.chat.domain.models.UserProfile
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.launch

/** Task form behavior ported from task_create_edit_modal.dart; custom Chaty controls requested by the user.
 *  Previously: New/Edit Task sheet with title
 *  + description inputs, 'Assign To' participant chips + Me chip, Low/Med/
 *  High/Urgent segmented priority, Today 6 PM / Tomorrow / Next Week quick
 *  chips + date picker, exact validation and error text, exact success
 *  snackbar strings, and the 23514 error mapping.
 *
 *  On the api (custom REST backend) branch, ChatyDataStore.createTaskAsync /
 *  updateTaskAsync delegate to ApiBackendService.createTask/updateTask, so
 *  this modal persists through [TasksController]; labels are a Supabase-only
 *  concept on this plane and are NOT sent (Dart REST path drops them). */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TaskCreateEditModal(
    controller: TasksController,
    colors: TaskColors,
    conversations: List<Conversation>,
    currentUser: UserProfile,
    getUser: (String) -> UserProfile?,
    sourceConversationId: String,
    existingTask: ChatTask? = null,
    initialTitle: String? = null,
    /** Hoisted per-account draft (see AppRoot): seed wins over existingTask
     *  values; every field change is reported so a configuration change or
     *  account switch cannot silently discard unsaved edits. */
    initialDraft: TaskDraftValues? = null,
    onDraftChange: ((TaskDraftValues) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSaved: (message: String) -> Unit,
    onError: (message: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(initialDraft?.title ?: existingTask?.title ?: initialTitle ?: "") }
    var description by remember { mutableStateOf(initialDraft?.description ?: existingTask?.description ?: "") }
    var selectedAssigneeIds by remember {
        mutableStateOf(
            initialDraft?.assigneeIds ?: existingTask?.assigneeIds ?: run {
                val me = currentUser.id
                val conversation = conversations.firstOrNull { it.id == sourceConversationId }
                val other = conversation?.participantIds?.firstOrNull { it != me }
                listOf(if (!other.isNullOrEmpty()) other else me)
            },
        )
    }
    var priority by remember {
        mutableStateOf(
            initialDraft?.priorityName?.let { n -> TaskPriority.entries.firstOrNull { it.name == n } }
                ?: existingTask?.priority ?: TaskPriority.medium,
        )
    }
    var dueDate by remember {
        // A saved empty draft means no deadline, not a request for the old default.
        // Prior Elvis chain silently replaced undated existing tasks with now + 3 days.
        mutableStateOf<Instant?>(when {
            initialDraft != null -> runCatching { Instant.parse(initialDraft.dueAtIso) }.getOrNull()
            existingTask != null -> existingTask.dueAt
            else -> Instant.now().plus(java.time.Duration.ofDays(3))
        })
    }
    var isSaving by remember { mutableStateOf(false) }
    if (onDraftChange != null) {
        androidx.compose.runtime.LaunchedEffect(title, description, selectedAssigneeIds, priority, dueDate) {
            onDraftChange.invoke(
                TaskDraftValues(
                    title = title,
                    description = description,
                    assigneeIds = selectedAssigneeIds,
                    priorityName = priority.name,
                    dueAtIso = dueDate?.toString().orEmpty(),
                ),
            )
        }
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val conversation = conversations.firstOrNull { it.id == sourceConversationId }
    // P2 (Bandi 2026-11-17): the Tasks tab hosts this sheet with no source conversation;
    // "shared in chat" was never true there.
    val sharesToChat = conversation != null
    val candidateIds = if (conversation != null) {
        conversation.participantIds
    } else {
        conversations.flatMap { it.participantIds }.distinct()
    }
    val candidateAssignees = candidateIds
        .filter { it != currentUser.id }
        .distinct()
        .mapNotNull { id ->
            getUser(id) ?: conversations.firstOrNull { it.isDirect && id in it.participantIds }?.let { direct ->
                val display = direct.title.trim().ifEmpty { id }
                UserProfile(
                    id = id,
                    displayName = display,
                    username = display,
                    avatarInitials = display.take(2).uppercase(),
                    avatarColorHex = "#3B82F6",
                    about = "",
                    lastSeenAt = Instant.EPOCH,
                )
            }
        }

    // P1 (Bandi 2026-11-17): the backend stores exactly one assignee
    // (ApiTasksClient.singleAssignee rejects 2+), so selection is single-select;
    // multi-tick previously guaranteed a save error.
    // Prior: toggling ADDED candidates (selectedAssigneeIds + userId).
    fun setAssignee(userId: String, selected: Boolean) {
        selectedAssigneeIds = if (selected) listOf(userId) else selectedAssigneeIds - userId
    }

    fun save() {
        if (isSaving) return
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) {
            errorMessage = "Task title is required."
            return
        }
        if (selectedAssigneeIds.isEmpty()) {
            errorMessage = "Select at least one assignee."
            return
        }
        isSaving = true
        errorMessage = null
        scope.launch {
            try {
                if (existingTask != null) {
                    // TAS-006: keep the editor open when the server did not confirm.
                    val saved = controller.updateTask(
                        taskId = existingTask.id,
                        title = trimmedTitle,
                        description = description.trim(),
                        assigneeIds = selectedAssigneeIds,
                        priority = priority.name,
                        dueAtIso = dueDate?.toString(),
                    )
                    if (!saved) throw Exception("Could not save changes. Please try again.")
                } else {
                    controller.createTask(
                        title = trimmedTitle,
                        description = description.trim(),
                        assigneeIds = selectedAssigneeIds,
                        priority = priority.name,
                        dueAtIso = dueDate?.toString(),
                    )
                }
                onDismiss()
                onSaved(
                    // Prior: if (existingTask == null) "Task \"$trimmedTitle\" created and shared in chat."
                    if (existingTask == null) {
                        if (sharesToChat) "Task \"$trimmedTitle\" created and shared in chat."
                        else "Task \"$trimmedTitle\" created."
                    } else "Task \"$trimmedTitle\" updated.",
                )
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                // AUDIT-TAS-1: rethrow cancellation; the broad catch below used to swallow it and
                // report a spurious save failure after the sheet was dismissed.
                throw cancelled
            } catch (error: Exception) {
                isSaving = false
                val message = (error.message ?: error.toString()).removePrefix("Exception: ")
                errorMessage = if (message.contains("23514")) {
                    "Task status could not be saved. Please retry after refreshing the chat."
                } else {
                    message
                }
            } finally {
                // Clear the gate on cancellation as well if this modal remains composed.
                isSaving = false
            }
        }
    }

    // material3 1.3.1 ModalBottomSheetDialog remembers its dialog window keyed only on (view,
    // density) (ModalBottomSheet.android.kt). MainActivity handles orientation|screenSize|
    // screenLayout itself (no recreation), so the stale window survives rotation, the sheet's
    // anchors collapse and a spurious dismiss fires, discarding the editor draft (upstream bug
    // issuetracker.google.com/issues/292204649; fixed upstream by recreating the window on
    // configuration change, androidx commit ca9123c5). Apply the same repair at the call site:
    // key the sheet on the configuration so rotation rebuilds the dialog window. The SheetState
    // is recreated WITH the window (see the fresh-state note below); the hoisted per-account draft
    // reseeds every field, so no user input is lost across the rebuild.
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    androidx.compose.runtime.key(configuration) {
    // fresh SheetState per recreated window. The rebuilt dialog's first anchor pass
    // measures sheetSize=0 (Expanded anchor absent) and AnchoredDraggableState.updateAnchors
    // retargets by closestAnchor(offset) WITHOUT confirmValueChange, so a SURVIVED state
    // (offset=0 at the top) snapped to Hidden and the sheet vanished (capture 40751995833).
    // A fresh state starts offset=NaN; the retarget then keeps targetValue and the sheet's own
    // LaunchedEffect show() lands on Expanded - the recovery the recreate() path already proves
    // (AccountDraftIsolationProofTest recreate + font2 legs). Scrim-tap, back, cancel and save
    // dismissal are untouched (onDismissRequest only via user paths; the draft stays hoisted).
    val sheetDensity = androidx.compose.ui.platform.LocalDensity.current
    val sheetState = androidx.compose.runtime.remember {
        androidx.compose.material3.SheetState(
            skipPartiallyExpanded = false,
            density = sheetDensity,
            initialValue = androidx.compose.material3.SheetValue.Expanded,
        )
    }
    // The sheet buds out of the button that opened it, at the lower right, and swells into place, like a cell dividing.
    val sheetBud = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    val sheetReduceMotion = com.example.chat.ui.kit.rememberChatyReduceMotion()
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (sheetReduceMotion) sheetBud.snapTo(1f) else sheetBud.animateTo(1f, androidx.compose.animation.core.spring(0.74f, 300f))
    }
    ModalBottomSheet(sheetState = sheetState, tonalElevation = 0.dp, containerColor = androidx.compose.ui.graphics.Color.Transparent, dragHandle = null, shape = com.example.chat.ui.kit.ChatyModalShape, onDismissRequest = { if (!isSaving) onDismiss() }) {
        Column(
            modifier = Modifier
                .chatyBudReveal({ sheetBud.value }, androidx.compose.ui.graphics.TransformOrigin(0.88f, 1f), com.example.chat.ui.kit.ChatyModalShape)
                .background(com.example.chat.ui.theme.LocalAppColors.current.surfaceElevated, com.example.chat.ui.kit.ChatyModalShape)
                // One bottom inset owner: max(IME, nav bar, cutout). Applied outside the scroller so the last rows
                // (Priority/Due/Save) can scroll fully clear of the OS nav bar; the sheet surface still extends behind it.
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 38.dp, height = 4.5.dp)
                    .align(Alignment.CenterHorizontally)
                    .background(colors.foregroundTertiary, RoundedCornerShape(999.dp)),
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (existingTask != null) "Edit Task" else "New Task",
                    color = colors.foreground,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                IconButton(onClick = { if (!isSaving) onDismiss() }) {
                    com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.close, semanticLabel = "Close", color = colors.foregroundSecondary)
                }
            }
            Spacer(Modifier.height(16.dp))
            com.example.chat.ui.kit.ChatyTaskField(
                value = title, onValueChange = { title = it }, placeholder = "Task Title", enabled = !isSaving,
                leadingIcon = { Icon(com.example.chat.ui.icons.ChatyGlyphVectors.of(com.example.chat.ui.icons.ChatyIconId.checklist), contentDescription = null, modifier = Modifier.size(20.dp)) },
            )
            Spacer(Modifier.height(12.dp))
            com.example.chat.ui.kit.ChatyTaskField(
                value = description, onValueChange = { description = it },
                placeholder = "Description & instructions (optional)", enabled = !isSaving, singleLine = false,
                leadingIcon = {
//Icon(Icons.Rounded.Notes, contentDescription = null, modifier = Modifier.size(20.dp))
                com.example.chat.ui.icons.ChatyPurposeIcon(com.example.chat.ui.icons.ChatyIconId.document, Icons.Rounded.Notes, contentDescription = null, modifier = Modifier.size(20.dp)) },
            )
            Spacer(Modifier.height(16.dp))
            Text("Assign To", color = colors.foreground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("Select who is responsible for this task:", color = colors.foregroundSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (candidate in candidateAssignees) {
                    val selected = candidate.id in selectedAssigneeIds
                    com.example.chat.ui.kit.ChatyChoiceTile(
                        label = candidate.displayName.split(" ").first(), selected = selected, enabled = !isSaving,
                        // Prior: role = androidx.compose.ui.semantics.Role.Checkbox,
                        onClick = { setAssignee(candidate.id, !selected) }, role = androidx.compose.ui.semantics.Role.RadioButton,
                    )
                }
                com.example.chat.ui.kit.ChatyChoiceTile(
                    label = "Me (${currentUser.displayName.split(" ").first()})",
                    selected = currentUser.id in selectedAssigneeIds, enabled = !isSaving,
                    onClick = { setAssignee(currentUser.id, currentUser.id !in selectedAssigneeIds) },
                    // Prior: role = androidx.compose.ui.semantics.Role.Checkbox,
                    role = androidx.compose.ui.semantics.Role.RadioButton,
                )
            }
            Spacer(Modifier.height(16.dp))
            Text("Priority", color = colors.foreground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(TaskPriority.low to "Low", TaskPriority.medium to "Med", TaskPriority.high to "High", TaskPriority.urgent to "Urgent").forEach { (value, label) ->
                    com.example.chat.ui.kit.ChatyChoiceTile(label, { priority = value }, Modifier.weight(1f),
                        selected = priority == value, enabled = !isSaving, role = androidx.compose.ui.semantics.Role.RadioButton)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Due Date", color = colors.foreground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            // One field: tap to pick the date and time in Chaty's own picker. No quick-pick chips.
            val zone = ZoneId.systemDefault()
            val due = dueDate?.atZone(zone)
            val is24 = android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)
            val dueLabel = due?.format(java.time.format.DateTimeFormatter.ofPattern(if (is24) "EEE d MMM yyyy, HH:mm" else "EEE d MMM yyyy, h:mm a"))
            val fieldShape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
            Row(
                Modifier.fillMaxWidth().clip(fieldShape)
                    .background(colors.foreground.copy(alpha = if (colors.isDark) 0.06f else 0.045f))
                    .clickable(enabled = !isSaving, role = androidx.compose.ui.semantics.Role.Button,
                        onClickLabel = "Choose due date and time") { showDatePicker = true }
                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.calendar, semanticLabel = null,
                    color = if (due == null) colors.foregroundSecondary else colors.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(dueLabel ?: "Add a date and time", Modifier.weight(1f).padding(vertical = 10.dp),
                    color = if (due == null) colors.foregroundSecondary else colors.foreground, fontSize = 14.5.sp,
                    fontWeight = if (due == null) FontWeight.Normal else FontWeight.SemiBold)
                if (due != null) {
                    androidx.compose.material3.IconButton(onClick = { dueDate = null }, enabled = !isSaving, modifier = Modifier.size(44.dp)) {
                        com.example.chat.ui.icons.ChatyIcon(com.example.chat.ui.icons.ChatyIconId.close, semanticLabel = "Remove due date",
                            color = colors.foregroundSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
            errorMessage?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    it,
                    color = colors.error,
                    fontSize = 13.sp,
                    // TAS-038: announce validation errors politely.
                    modifier = Modifier.semantics {
                        liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                        error(it)
                    },
                )
            }
            Spacer(Modifier.height(20.dp))
            com.example.chat.ui.kit.ChatyChoiceTile(
                // Prior: if (existingTask == null) "Create & Share in Chat"
                label = if (isSaving) "Saving..." else if (existingTask == null) {
                    if (sharesToChat) "Create & Share in Chat" else "Create Task"
                } else "Save Changes",
                onClick = ::save, enabled = !isSaving, prominent = true, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    } // key(configuration)

    if (showDatePicker) {
        com.example.chat.ui.kit.ChatyDueDateTimePicker(dueDate, { showDatePicker = false }) { selected ->
            dueDate = selected
            showDatePicker = false
        }
    }
}

/** Serializable-safe hoisted draft for [TaskCreateEditModal]; strings/lists
 *  only so it can live in per-account saveable storage without leaking
 *  across accounts. */
data class TaskDraftValues(
    val title: String,
    val description: String,
    val assigneeIds: List<String>,
    val priorityName: String,
    val dueAtIso: String,
)

/** Structured draft <-> Bundle-safe string-map codec. Indexed keys instead of
 *  a joined delimiter so assignee ids round-trip exactly regardless of their
 *  characters. */
object TaskDraftCodec {
    fun encode(d: TaskDraftValues): Map<String, String> {
        val out = linkedMapOf(
            "title" to d.title,
            "description" to d.description,
            "priority" to d.priorityName,
            "dueAt" to d.dueAtIso,
            "assigneeCount" to d.assigneeIds.size.toString(),
        )
        d.assigneeIds.forEachIndexed { i, id -> out["assignee.$i"] = id }
        return out
    }

    fun decode(e: Map<String, String>): TaskDraftValues {
        val n = e["assigneeCount"]?.toIntOrNull() ?: 0
        val ids = (0 until n).mapNotNull { e["assignee.$it"] }
        return TaskDraftValues(
            title = e["title"] ?: "",
            description = e["description"] ?: "",
            assigneeIds = ids,
            priorityName = e["priority"] ?: "medium",
            dueAtIso = e["dueAt"] ?: "",
        )
    }
}
