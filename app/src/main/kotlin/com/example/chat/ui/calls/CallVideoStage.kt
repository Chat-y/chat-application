package com.example.chat.ui.calls

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.example.chat.data.services.CallVideoSurfaceProvider
import com.example.chat.data.services.ChatyCallSession
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatySprings
import com.example.chat.ui.kit.specOrSnap
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Which picture of a 1:1 video call is the big one. Kept outside the screen, one per call, so the phone's floating
 * window and the full call screen always show the same arrangement. A new call starts with the other person big.
 */
class CallVideoSwapState {
    private var swappedCallId by mutableStateOf<String?>(null)

    /** True when your own camera is the big picture for [callId]. Only possible while their video is there. */
    fun selfIsBig(callId: String, remoteVideo: Boolean): Boolean = remoteVideo && swappedCallId == callId

    /** Tapping the small picture swaps the two. Does nothing until their video is there. */
    fun toggle(callId: String, remoteVideo: Boolean) {
        if (!remoteVideo) return
        swappedCallId = if (swappedCallId == callId) null else callId
    }

    /** A call that ended forgets its arrangement. */
    fun forget(callId: String) { if (swappedCallId == callId) swappedCallId = null }

    companion object {
        /** The one used by the app's call screens. */
        val shared = CallVideoSwapState()
    }
}

/** Where the small picture rests. It snaps to the nearest of the four corners when let go. */
enum class SelfViewCorner { TopStart, TopEnd, BottomStart, BottomEnd }

/** The small picture's size and resting places, worked out in pixels. Pure, so it is tested on the JVM. */
object CallSelfViewGeometry {
    /** Height over width, kept between a landscape 4:3 and a tall 9:16 picture. Portrait 3:4 until frames arrive. */
    fun heightRatio(frameWidth: Int, frameHeight: Int): Float =
        if (frameWidth <= 0 || frameHeight <= 0) 4f / 3f else (frameHeight.toFloat() / frameWidth).coerceIn(0.75f, 16f / 9f)

    /** Top-left of the small picture at [corner], inside [left, top, right, bottom]. */
    fun cornerOffset(corner: SelfViewCorner, tile: Size, left: Float, top: Float, right: Float, bottom: Float): Offset {
        val x = if (corner == SelfViewCorner.TopStart || corner == SelfViewCorner.BottomStart) left else (right - tile.width).coerceAtLeast(left)
        val y = if (corner == SelfViewCorner.TopStart || corner == SelfViewCorner.TopEnd) top else (bottom - tile.height).coerceAtLeast(top)
        return Offset(x, y)
    }

    /**
     * The corner a picture let go at [position] (its top-left) moving at [velocity] should settle in. A fling
     * carries it a little further, the way the phone's own floating windows behave.
     */
    fun nearestCorner(position: Offset, velocity: Offset, tile: Size, left: Float, top: Float, right: Float, bottom: Float): SelfViewCorner {
        val cx = position.x + tile.width / 2f + velocity.x * 0.15f
        val cy = position.y + tile.height / 2f + velocity.y * 0.15f
        val end = cx > (left + right) / 2f
        val lower = cy > (top + bottom) / 2f
        return when {
            !end && !lower -> SelfViewCorner.TopStart
            end && !lower -> SelfViewCorner.TopEnd
            !end -> SelfViewCorner.BottomStart
            else -> SelfViewCorner.BottomEnd
        }
    }
}

/**
 * The two pictures of a 1:1 video call: one fills the screen, the other floats in a corner with rounded corners, a
 * soft shadow and a thin edge. The small one can be dragged and snaps to the nearest corner, and a tap on it
 * swaps the two. [overlay] (the call's names and controls) sits between the big and the small picture.
 *
 * In Android's floating window ([compact]) the same arrangement shows, smaller and without gestures.
 */
@Composable
internal fun CallVideoStage(
    session: ChatyCallSession,
    surfaces: CallVideoSurfaceProvider?,
    /** The other person's video is on screen (or a stand-in for it, in previews). */
    remoteVideo: Boolean,
    /** Your own picture is shown at all. */
    showSelf: Boolean,
    compact: Boolean,
    /** Room kept free above and below the small picture, for the call's own bars. */
    reserveTop: Dp,
    reserveBottom: Dp,
    swap: CallVideoSwapState,
    onTouch: () -> Unit,
    /** Shows a small flip button on your picture while it is the small one. Null hides it. */
    onSwitchCamera: (() -> Unit)? = null,
    remoteStandIn: @Composable () -> Unit,
    overlay: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val reduce = callMotion().reduce
    val scope = rememberCoroutineScope()
    val selfBig = swap.selfIsBig(session.callId, remoteVideo)
    val progress = remember(session.callId) { Animatable(if (selfBig) 1f else 0f) }
    LaunchedEffect(selfBig) { progress.animateTo(if (selfBig) 1f else 0f, ChatySprings.expand.specOrSnap(reduce)) }
    var localShape by remember(session.callId) { mutableStateOf(0 to 0) }
    var remoteShape by remember(session.callId) { mutableStateOf(0 to 0) }
    var corner by remember(session.callId) { mutableStateOf(SelfViewCorner.TopEnd) }
    val touched by rememberUpdatedState(onTouch)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fullW = constraints.maxWidth.toFloat()
        val fullH = constraints.maxHeight.toFloat()
        val insets = WindowInsets.safeDrawing
        val margin = with(density) { (if (compact) 6.dp else 12.dp).toPx() }
        val left = (if (compact) 0 else insets.getLeft(density, direction)) + margin
        val right = fullW - (if (compact) 0 else insets.getRight(density, direction)) - margin
        val top = (if (compact) 0 else insets.getTop(density)) + margin + with(density) { reserveTop.toPx() }
        val bottom = fullH - (if (compact) 0 else insets.getBottom(density)) - margin - with(density) { reserveBottom.toPx() }
        val smallShape = if (selfBig) remoteShape else localShape
        val tileW = if (compact) fullW * 0.32f else minOf(fullW * 0.30f, with(density) { 124.dp.toPx() })
        val tileH = minOf(tileW * CallSelfViewGeometry.heightRatio(smallShape.first, smallShape.second), (bottom - top).coerceAtLeast(tileW * 0.75f))
        val tile = Size(tileW, tileH)
        val target = CallSelfViewGeometry.cornerOffset(corner, tile, left, top, right.coerceAtLeast(left + tileW), bottom.coerceAtLeast(top + tileH))
        val position = remember(session.callId) { Animatable(target, Offset.VectorConverter) }
        var dragging by remember { mutableStateOf(false) }
        // Settles in its corner again whenever the room around it changes (bars shown or hidden, a swap, rotation).
        LaunchedEffect(target, dragging, compact) {
            if (dragging) return@LaunchedEffect
            if (compact) position.snapTo(target) else position.animateTo(target, ChatySprings.arrive.specOrSnap(reduce))
        }
        val radius = with(density) { (if (compact) 10.dp else 18.dp).toPx() }
        val shadow = with(density) { 14.dp.toPx() }

        /** Places a picture between full screen (0) and the small corner window (1). */
        fun Modifier.between(amount: () -> Float): Modifier = this
            .layout { measurable, _ ->
                val t = amount()
                val w = (fullW + (tile.width - fullW) * t).roundToInt().coerceAtLeast(1)
                val h = (fullH + (tile.height - fullH) * t).roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place((position.value.x * t).roundToInt(), (position.value.y * t).roundToInt())
                }
            }
            .graphicsLayer {
                val t = amount()
                shape = RoundedCornerShape(radius * t)
                clip = true
                shadowElevation = shadow * t
            }

        val smallGestures = Modifier
            .pointerInput(session.callId, remoteVideo, compact) {
                if (compact) return@pointerInput
                detectTapGestures { touched(); swap.toggle(session.callId, remoteVideo) }
            }
            .pointerInput(session.callId, compact, left, top, right, bottom, tile) {
                if (compact) return@pointerInput
                val speed = VelocityTracker()
                var finger = Offset.Zero
                detectDragGestures(
                    onDragStart = { dragging = true; speed.resetTracking(); finger = position.value },
                    onDragEnd = {
                        touched()
                        val v = speed.calculateVelocity().let { Offset(it.x, it.y) }
                        corner = CallSelfViewGeometry.nearestCorner(position.value, v, tile, left, top, right, bottom)
                        val goal = CallSelfViewGeometry.cornerOffset(corner, tile, left, top, right.coerceAtLeast(left + tile.width), bottom.coerceAtLeast(top + tile.height))
                        scope.launch { position.animateTo(goal, ChatySprings.arrive.specOrSnap(reduce), v); dragging = false }
                    },
                    onDragCancel = { dragging = false },
                ) { change, drag ->
                    change.consume()
                    finger = Offset(
                        (finger.x + drag.x).coerceIn(left, (right - tile.width).coerceAtLeast(left)),
                        (finger.y + drag.y).coerceIn(top, (bottom - tile.height).coerceAtLeast(top)),
                    )
                    val next = finger
                    speed.addPosition(change.uptimeMillis, next)
                    scope.launch { position.snapTo(next) }
                }
            }

        val edge = Color.White.copy(alpha = 0.18f)
        if (remoteVideo) {
            val small = selfBig
            Box(
                Modifier.zIndex(if (small) 2f else 0f).between { progress.value }
                    .then(if (small) smallGestures.then(Modifier.border(1.dp, edge, RoundedCornerShape(if (compact) 10.dp else 18.dp))) else Modifier)
                    .then(if (small && !compact) Modifier.semantics {
                        contentDescription = "Video from ${session.remoteDisplayName}. Tap to make it big"
                        onClick("Swap videos") { swap.toggle(session.callId, remoteVideo); true }
                    } else Modifier),
            ) {
                if (surfaces != null && surfaces.hasRemoteVideo) CallVideoTile(session, surfaces, local = false, mirror = false) { w, h -> remoteShape = w to h }
                else remoteStandIn()
            }
        }
        Box(Modifier.zIndex(1f).fillMaxSize()) { overlay() }
        if (showSelf) {
            val small = !selfBig
            Box(
                Modifier.zIndex(if (small) 2f else 0f).between { if (remoteVideo) 1f - progress.value else 1f }
                    .background(Color(0xFF1C222B))
                    .then(if (small) smallGestures.then(Modifier.border(1.dp, edge, RoundedCornerShape(if (compact) 10.dp else 18.dp))) else Modifier)
                    .then(if (small && !compact) Modifier.semantics {
                        contentDescription = if (remoteVideo) "Your video. Tap to make it big, drag to move" else "Your video. Drag to move"
                        if (remoteVideo) onClick("Swap videos") { swap.toggle(session.callId, remoteVideo); true }
                    } else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (!session.isCameraOff && surfaces != null) {
                    CallVideoTile(session, surfaces, local = true, mirror = surfaces.mirrorLocalPreview) { w, h -> localShape = w to h }
                } else SelfStandIn(cameraOff = session.isCameraOff, compact = compact)
                if (small && !compact && onSwitchCamera != null && !session.isCameraOff) {
                    // Draggable local preview PiP: its flip button keeps a 48 dp touch target.
                    IconButton(onClick = onSwitchCamera, modifier = Modifier.align(Alignment.BottomEnd).size(48.dp)) {
                        Box(Modifier.size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                            ChatyIcon(ChatyIconId.cameraSwitch, size = 16.dp, color = Color.White, semanticLabel = "Switch camera")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelfStandIn(cameraOff: Boolean, compact: Boolean) {
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF2A3340), Color(0xFF151A21)))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ChatyIcon(if (cameraOff) ChatyIconId.callVideoOff else ChatyIconId.profile, size = if (compact) 18.dp else 28.dp, color = Color.White.copy(alpha = 0.78f))
            if (!compact) {
                Spacer(Modifier.height(6.dp))
                Text(if (cameraOff) "Camera off" else "You", color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp)
            }
        }
    }
}

/**
 * One call picture. Uses a TextureView renderer where the call can feed one, so it clips to rounded corners and
 * animates; otherwise the SurfaceViewRenderer the screen used before.
 */
@Composable
private fun CallVideoTile(session: ChatyCallSession, surfaces: CallVideoSurfaceProvider, local: Boolean, mirror: Boolean, onShape: (Int, Int) -> Unit) {
    if (!surfaces.supportsVideoSinks) {
        if (local) LocalVideoSurface(session.callId, surfaces, mirror) else RemoteVideoSurface(session, surfaces)
        return
    }
    val shape by rememberUpdatedState(onShape)
    val binding = if (local) surfaces.localRendererBindingIdentity else surfaces.remoteRendererBindingIdentity
    // A new track or a new call makes a new renderer; the old one lets go of its own track first.
    key(session.callId, RendererProviderIdentity(surfaces), RendererProviderIdentity(binding)) {
        val owner = surfaces
        AndroidView(
            factory = { context ->
                CallTextureVideoView(context, if (local) "call-local" else "call-remote").apply {
                    onFrameShape = { w, h -> shape(w, h) }
                    runCatching {
                        init(owner.eglContext)
                        setMirror(mirror)
                        if (local) owner.attachLocalSink(this) else owner.attachRemoteSink(this)
                    }.onFailure { android.util.Log.w("CallVideoRenderer", "Video could not attach") }
                }
            },
            update = { view -> view.setMirror(mirror) },
            modifier = Modifier.fillMaxSize(),
            onRelease = { view -> owner.detachSink(view); view.release() },
        )
    }
}
