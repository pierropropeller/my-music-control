package io.molly.music.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

/**
 * Long-press drag reorder. The underlying list is not mutated while the finger moves;
 * other slots animate aside, and the final order is written once on lift.
 */
class DragState {
    var draggingId by mutableStateOf<String?>(null)
    var fromIndex by mutableIntStateOf(-1)
    var hoverIndex by mutableIntStateOf(-1)
    var dx by mutableFloatStateOf(0f)
    var dy by mutableFloatStateOf(0f)

    // Retain the actual lift position while the committed item moves to its new layout slot.
    var releaseId by mutableStateOf<String?>(null)
    var releaseFrom by mutableIntStateOf(-1)
    var releaseDx by mutableIntStateOf(0)
    var releaseDy by mutableIntStateOf(0)
    var releaseToken by mutableIntStateOf(0)

    fun finish(id: String, from: Int, to: Int) {
        releaseId = id
        releaseFrom = from
        releaseDx = dx.roundToInt()
        releaseDy = dy.roundToInt()
        releaseToken++
        draggingId = null
        fromIndex = -1
        hoverIndex = -1
        dx = 0f
        dy = 0f
    }
}

@Composable
fun rememberDragState() = remember { DragState() }

fun Modifier.longPressReorder(
    id: String,
    index: Int,
    count: Int,
    state: DragState,
    cellW: Float,
    cellH: Float,
    cols: Int = 1,
    onCommit: (from: Int, to: Int) -> Unit,
): Modifier = this.pointerInput(id, index, count, cellW, cellH, cols) {
    detectDragGesturesAfterLongPress(
        onDragStart = {
            state.draggingId = id
            state.fromIndex = index
            state.hoverIndex = index
            state.dx = 0f
            state.dy = 0f
        },
        onDragEnd = {
            val from = state.fromIndex
            val to = state.hoverIndex.coerceIn(0, (count - 1).coerceAtLeast(0))
            if (from >= 0) {
                state.finish(id, from, to)
                if (from != to) onCommit(from, to)
            }
        },
        onDragCancel = {
            val from = state.fromIndex
            if (from >= 0) state.finish(id, from, from)
        },
        onDrag = { change, amount ->
            change.consume()
            state.dx += amount.x
            state.dy += amount.y
            val shiftCols = if (cols > 1 && cellW > 0f) (state.dx / cellW).roundToInt() else 0
            val shiftRows = if (cellH > 0f) (state.dy / cellH).roundToInt() else 0
            val target = (state.fromIndex + shiftCols + shiftRows * cols).coerceIn(0, (count - 1).coerceAtLeast(0))
            if (target != state.hoverIndex) state.hoverIndex = target
        },
    )
}

/** Follow the finger while dragged; on lift, spring from that exact point into the new slot. */
@Composable
fun Modifier.reorderSlot(
    id: String,
    index: Int,
    state: DragState,
    cellW: Float,
    cellH: Float,
    cols: Int = 1,
): Modifier {
    val active = state.draggingId == id
    val releasing = state.releaseId == id
    val releaseToken = state.releaseToken
    val from = state.fromIndex
    val hover = state.hoverIndex
    val target = when {
        active -> IntOffset(state.dx.roundToInt(), state.dy.roundToInt())
        from < 0 || hover < 0 || from == hover -> IntOffset.Zero
        from < hover && index in (from + 1)..hover -> slotDelta(index, index - 1, cellW, cellH, cols)
        from > hover && index in hover until from -> slotDelta(index, index + 1, cellW, cellH, cols)
        else -> IntOffset.Zero
    }
    val releaseStart = if (releasing) {
        slotDelta(index, state.releaseFrom, cellW, cellH, cols) + IntOffset(state.releaseDx, state.releaseDy)
    } else IntOffset.Zero
    val anim = remember(id) { Animatable(IntOffset.Zero, IntOffset.VectorConverter) }
    var snappedReleaseToken by remember(id) { mutableIntStateOf(-1) }
    // LaunchedEffect starts after the first frame. Supply the lift position synchronously for
    // that frame too, otherwise the item appears at its new slot for one frame before snapping back.
    val awaitingReleaseSnap = releasing && snappedReleaseToken != releaseToken
    LaunchedEffect(id, active, releasing, releaseToken, if (active) IntOffset.Zero else target) {
        when {
            active -> anim.snapTo(IntOffset.Zero)
            releasing -> {
                // Layout has committed the new index. Convert the old absolute finger position
                // into an offset from this new slot, then animate only the remaining distance.
                anim.snapTo(releaseStart)
                snappedReleaseToken = releaseToken
                anim.animateTo(IntOffset.Zero, spring(stiffness = 700f, dampingRatio = 0.85f))
                if (state.releaseId == id && state.releaseToken == releaseToken) state.releaseId = null
            }
            else -> anim.animateTo(target, spring(stiffness = 700f, dampingRatio = 0.85f))
        }
    }
    return this
        .zIndex(if (active || releasing) 4f else 0f)
        .offset {
            when {
                active -> target
                awaitingReleaseSnap -> releaseStart
                else -> anim.value
            }
        }
}

private fun slotDelta(from: Int, to: Int, cellW: Float, cellH: Float, cols: Int): IntOffset {
    fun x(i: Int) = (i % cols) * cellW
    fun y(i: Int) = (i / cols) * cellH
    return IntOffset((x(to) - x(from)).roundToInt(), (y(to) - y(from)).roundToInt())
}

/** Molly's supplied outline play icon; framed on grid covers, bare on list rows. */
@Composable
fun PlayJump(enabled: Boolean, framed: Boolean = true, onClick: () -> Unit) {
    if (!enabled) return
    if (!framed) {
        Box(Modifier.size(40.dp).clickNoRipple(onClick), contentAlignment = Alignment.Center) {
            MmIcon(io.molly.music.R.drawable.ic_mm_play_outline, "播放歌單", P.ink, 26.dp)
        }
        return
    }
    Box(
        Modifier.size(38.dp).clip(CircleShape)
            .background(P.card)
            .border(1.5.dp, P.ink, CircleShape)
            .clickNoRipple(onClick),
        contentAlignment = Alignment.Center,
    ) {
        MmIcon(io.molly.music.R.drawable.ic_mm_play_outline, "播放歌單", P.ink, 20.dp)
    }
}
