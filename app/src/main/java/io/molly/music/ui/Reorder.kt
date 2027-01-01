package io.molly.music.ui

import androidx.compose.animation.core.animateIntOffsetAsState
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
            val to = state.hoverIndex
            state.draggingId = null
            state.fromIndex = -1
            state.hoverIndex = -1
            state.dx = 0f
            state.dy = 0f
            if (from >= 0 && to >= 0 && from != to) onCommit(from, to)
        },
        onDragCancel = {
            state.draggingId = null
            state.fromIndex = -1
            state.hoverIndex = -1
            state.dx = 0f
            state.dy = 0f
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

/** Follow the finger while dragged; other items spring into the vacated slot. */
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
    val from = state.fromIndex
    val hover = state.hoverIndex
    val target = when {
        active -> IntOffset(state.dx.roundToInt(), state.dy.roundToInt())
        from < 0 || hover < 0 || from == hover -> IntOffset.Zero
        from < hover && index in (from + 1)..hover -> slotDelta(index, index - 1, cellW, cellH, cols)
        from > hover && index in hover until from -> slotDelta(index, index + 1, cellW, cellH, cols)
        else -> IntOffset.Zero
    }
    val anim by animateIntOffsetAsState(
        targetValue = target,
        animationSpec = spring(stiffness = 700f, dampingRatio = 0.85f),
        label = "reorder-$id",
    )
    return this
        .zIndex(if (active) 4f else 0f)
        .offset { if (active) target else anim }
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
