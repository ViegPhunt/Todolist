package vn.personal.todolist

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun TaskRow(
    task: Task,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    editor: (@Composable (Modifier) -> Unit)?,
    onDelete: () -> Unit,
    modifier: Modifier,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragStop: () -> Unit,
    onDragCancel: () -> Unit,
    onStep: (Int) -> Boolean,
) {
    val startDrag by rememberUpdatedState(onDragStart)
    val tickInteraction = remember { MutableInteractionSource() }
    val titleInteraction = remember { MutableInteractionSource() }
    val tickPressed by tickInteraction.collectIsPressedAsState()
    val titlePressed by titleInteraction.collectIsPressedAsState()
    val drag by rememberUpdatedState(onDrag)
    val stopDrag by rememberUpdatedState(onDragStop)
    val cancelDrag by rememberUpdatedState(onDragCancel)
    val actionWidth = 64.dp
    val revealDistance = with(LocalDensity.current) { actionWidth.toPx() }
    var revealed by remember(task.id) { mutableStateOf(false) }
    var dragOffset by remember(task.id) { mutableStateOf<Float?>(null) }
    val offset = remember(task.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()

    Box(
        modifier.fillMaxWidth().clipToBounds().draggable(
            state = rememberDraggableState { delta ->
                dragOffset = ((dragOffset ?: offset.value) + delta).coerceIn(-revealDistance, 0f)
            },
            orientation = Orientation.Horizontal,
            onDragStopped = {
                val end = dragOffset ?: offset.value
                revealed = end <= -revealDistance / 2
                offset.snapTo(end)
                dragOffset = null
                offset.animateTo(if (revealed) -revealDistance else 0f)
            },
        ),
    ) {
        val visibleWidth = -(dragOffset ?: offset.value)
        Row(
            Modifier.fillMaxWidth()
                .absoluteOffset { IntOffset(-visibleWidth.roundToInt(), 0) }
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (tickPressed || titlePressed) MaterialTheme.colorScheme.surfaceVariant
                    else MaterialTheme.colorScheme.background,
                )
                .semantics {
                    customActions = listOf(CustomAccessibilityAction(
                        if (revealed) "Hide delete button" else "Show delete button",
                    ) {
                        revealed = !revealed
                        scope.launch { offset.animateTo(if (revealed) -revealDistance else 0f) }
                        true
                    }, CustomAccessibilityAction("Move task up") { onStep(-1) },
                        CustomAccessibilityAction("Move task down") { onStep(1) },
                    )
                }
                .taskRowSpacing(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(TaskCheckmarkSlot)
                    .toggleable(
                        value = task.done,
                        interactionSource = tickInteraction,
                        indication = null,
                        role = Role.Checkbox,
                        onValueChange = onToggle,
                    )
                    .semantics { contentDescription = task.title },
                contentAlignment = Alignment.CenterStart,
            ) { TaskCheckmark(task.done) }
            if (editor != null) {
                editor(Modifier.weight(1f))
            } else Text(
                task.title,
                modifier = Modifier.weight(1f)
                    .clickable(interactionSource = titleInteraction, indication = null, onClick = onEdit)
                    .padding(vertical = 8.dp),
                color = if (task.done) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onBackground,
                textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                style = MaterialTheme.typography.bodyLarge,
            )
            Box(
                Modifier.size(48.dp).pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { startDrag() },
                        onDragEnd = { stopDrag() },
                        onDragCancel = { cancelDrag() },
                    ) { change, delta ->
                        change.consume()
                        drag(delta)
                    }
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_drag_handle),
                    contentDescription = "Reorder task",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                )
            }
        }
        if (visibleWidth > 0f) {
            FilledIconButton(
                onClick = { if (revealed) onDelete() },
                modifier = Modifier.align(Alignment.CenterEnd)
                    .absoluteOffset { IntOffset((revealDistance - visibleWidth).roundToInt(), 0) }
                    .padding(end = 8.dp)
                    .size(48.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = Color(0xFFFFA3A3),
                    contentColor = Color(0xFF641919),
                ),
            ) {
                Icon(painterResource(R.drawable.ic_delete), contentDescription = "Delete task")
            }
        }
    }
}

internal val TaskCheckmarkSlot = 36.dp

internal fun Modifier.taskRowSpacing(): Modifier =
    heightIn(min = 52.dp).padding(start = 8.dp, top = 2.dp, bottom = 2.dp)

@Composable
internal fun TaskCheckmark(done: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(22.dp)
            .background(if (done) colors.onBackground else Color.Transparent, CircleShape)
            .border(1.5.dp, colors.onBackground, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colors.background,
            )
        }
    }
}
