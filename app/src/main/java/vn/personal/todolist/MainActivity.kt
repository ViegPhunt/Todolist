package vn.personal.todolist

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal const val ACTION_ADD = "vn.personal.todolist.ADD"

class MainActivity : ComponentActivity() {
    private val model by viewModels<TaskViewModel> {
        viewModelFactory { initializer { TaskViewModel((application as TodoApplication).tasks) } }
    }
    private var showAdd by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showAdd = savedInstanceState?.getBoolean("showAdd") ?: (intent.action == ACTION_ADD)
        val preferences = themePreferences()
        setContent {
            var theme by remember { mutableStateOf(preferences.readTheme()) }
            val dark = when (theme) {
                AppTheme.SYSTEM -> isSystemInDarkTheme()
                AppTheme.LIGHT -> false
                AppTheme.DARK -> true
            }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            MaterialTheme(colorScheme = monochromeColors(dark)) {
                val tasks by model.tasks.collectAsStateWithLifecycle(initialValue = emptyList())
                var tasksBeforeSave by remember { mutableStateOf<List<Task>?>(null) }
                var savedTaskId by remember { mutableStateOf<Long?>(null) }
                val snackbar = remember { SnackbarHostState() }
                LaunchedEffect(tasks, savedTaskId) {
                    val id = savedTaskId ?: return@LaunchedEffect
                    if (tasks.any { it.id == id }) {
                        showAdd = false
                        tasksBeforeSave = null
                        savedTaskId = null
                    }
                }
                Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
                    TaskList(
                        tasks = tasksBeforeSave ?: tasks,
                        modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                        theme = theme,
                        dark = dark,
                        onThemeChange = {
                            theme = it
                            preferences.edit().putString(THEME_KEY, it.name).apply()
                            (application as TodoApplication).onThemeChanged(it)
                        },
                        onAdd = { showAdd = true },
                        showAdd = showAdd,
                        saving = tasksBeforeSave != null,
                        onCancel = { showAdd = false },
                        onSave = { title ->
                            if (tasksBeforeSave == null) {
                                tasksBeforeSave = tasks
                                lifecycleScope.launch {
                                    val id = model.add(title)
                                    if (id != null) {
                                        savedTaskId = id
                                    } else {
                                        tasksBeforeSave = null
                                        snackbar.showSnackbar("Could not save task")
                                    }
                                }
                            }
                        },
                        onRename = { id, title ->
                            val saved = model.change { rename(id, title) }
                            if (!saved) lifecycleScope.launch { snackbar.showSnackbar("Could not rename task") }
                            saved
                        },
                        onToggle = { task, done ->
                            lifecycleScope.launch {
                                if (!model.change { setDone(task.id, done) }) {
                                    snackbar.showSnackbar("Could not update task")
                                }
                            }
                        },
                        onMove = { id, targetId ->
                            val saved = model.change { move(id, targetId) }
                            if (!saved) {
                                lifecycleScope.launch { snackbar.showSnackbar("Could not move task") }
                            }
                            saved
                        },
                        onDelete = { task ->
                            lifecycleScope.launch {
                                if (!model.change { delete(task.id) }) {
                                    snackbar.showSnackbar("Could not delete task")
                                }
                            }
                        },
                    )
                }

            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("showAdd", showAdd)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_ADD) showAdd = true
    }
}

class TaskViewModel(private val repository: TaskRepository) : ViewModel() {
    val tasks = repository.all

    suspend fun add(title: String): Long? = attempt { repository.add(title) }

    suspend fun change(action: suspend TaskRepository.() -> Unit): Boolean {
        return attempt { repository.action() } != null
    }

    private suspend fun <T> attempt(action: suspend () -> T): T? {
        return try {
            action()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            android.util.Log.e("TodoList", "Could not save task", error)
            null
        }
    }
}

@Composable
private fun TaskList(
    tasks: List<Task>,
    modifier: Modifier,
    theme: AppTheme,
    dark: Boolean,
    onThemeChange: (AppTheme) -> Unit,
    onAdd: () -> Unit,
    showAdd: Boolean,
    saving: Boolean,
    onCancel: () -> Unit,
    onSave: (String) -> Unit,
    onToggle: (Task, Boolean) -> Unit,
    onRename: suspend (Long, String) -> Boolean,
    onDelete: (Task) -> Unit,
    onMove: suspend (Long, Long) -> Boolean,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var pendingOrder by remember { mutableStateOf<List<Long>?>(null) }
    val taskIds = remember(tasks) { tasks.map { it.id } }
    val displayedTasks = pendingOrder?.let { order ->
        val ranks = order.withIndex().associate { it.value to it.index }
        tasks.sortedBy { ranks[it.id] ?: Int.MAX_VALUE }
    } ?: tasks
    LaunchedEffect(taskIds, pendingOrder) {
        val order = pendingOrder ?: return@LaunchedEffect
        if (taskIds.filter { it in order } == order.filter { it in taskIds }) pendingOrder = null
    }

    fun moveTask(id: Long, targetId: Long): Boolean {
        if (pendingOrder != null || id == targetId) return false
        val from = taskIds.indexOf(id)
        val to = taskIds.indexOf(targetId)
        if (from < 0 || to < 0) return false

        // Keep the viewport at the same position when its first visible key moves.
        listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        pendingOrder = taskIds.toMutableList().apply { add(to, removeAt(from)) }
        scope.launch {
            if (!onMove(id, targetId)) pendingOrder = null
        }
        return true
    }
    var draggedId by remember { mutableStateOf<Long?>(null) }
    var dragCenter by remember { mutableFloatStateOf(0f) }
    val dragSource by remember {
        derivedStateOf { listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == draggedId } }
    }
    val dropTarget by remember {
        derivedStateOf {
            dragSource?.let {
                listState.layoutInfo.visibleItemsInfo.filter { it.key is Long }
                    .minByOrNull { kotlin.math.abs(dragCenter - it.center) }
            }
        }
    }
    var draft by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editText by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var renaming by remember { mutableStateOf(false) }
    var draftBounds by remember { mutableStateOf(Rect.Zero) }
    var listOrigin by remember { mutableStateOf(Offset.Zero) }
    val keyboard = LocalSoftwareKeyboardController.current
    val finishDraft by rememberUpdatedState {
        if (!saving) {
            keyboard?.hide()
            if (draft.text.isBlank()) onCancel() else onSave(draft.text)
        }
    }
    val finishEdit by rememberUpdatedState {
        val id = editingId
        if (id != null && !renaming) {
            val title = editText.text.trim()
            keyboard?.hide()
            if (title.isEmpty() || title == tasks.firstOrNull { it.id == id }?.title) {
                editingId = null
            } else {
                renaming = true
                scope.launch {
                    if (onRename(id, title)) editingId = null
                    renaming = false
                }
            }
        }
    }
    val outsideTap = if (showAdd || editingId != null) {
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (draftBounds != Rect.Zero && !draftBounds.contains(listOrigin + down.position)) {
                    val up = waitForUpOrCancellation(PointerEventPass.Initial)
                    if (up != null && (up.position - down.position).getDistance() <= viewConfiguration.touchSlop) {
                        if (editingId != null) finishEdit() else finishDraft()
                    }
                }
            }
        }
    } else Modifier

    LaunchedEffect(showAdd) {
        if (showAdd) editingId = null
        if (showAdd && listState.layoutInfo.visibleItemsInfo.none { it.key == "draft" }) {
            listState.scrollToItem(tasks.size)
        }
        if (!showAdd) {
            draft = TextFieldValue()
        }
    }
    Column(
        modifier.fillMaxSize()
            .onGloballyPositioned { listOrigin = it.positionInRoot() }
            .then(outsideTap)
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("TODO", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
            ThemeMenu(theme, onThemeChange)
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = onAdd,
                enabled = !showAdd && editingId == null,
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (dark) Color(0xFF494949) else Color.Black,
                    contentColor = Color.White,
                ),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = "Add task")
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.imePadding().clipToBounds(),
            contentPadding = PaddingValues(vertical = 16.dp),
        ) {
            if (tasks.isEmpty() && !showAdd) item { Text("No tasks yet.") }
            itemsIndexed(displayedTasks, key = { _, task -> task.id }) { index, task ->
                val dragging = draggedId == task.id
                val source = dragSource
                val target = dropTarget
                val gapOffset by animateFloatAsState(
                    when {
                        source == null || target == null -> 0f
                        index > source.index && index <= target.index -> -source.size.toFloat()
                        index < source.index && index >= target.index -> source.size.toFloat()
                        else -> 0f
                    },
                )
                TaskRow(
                    task,
                    onToggle = { onToggle(task, it) },
                    onEdit = {
                        if (!showAdd && editingId == null) {
                            draftBounds = Rect.Zero
                            editText = TextFieldValue(task.title, selection = TextRange(task.title.length))
                            editingId = task.id
                        }
                    },
                    editor = if (editingId == task.id) {
                        { fieldModifier ->
                            TaskTitleField(editText, { editText = it }, renaming, finishEdit,
                                fieldModifier.onGloballyPositioned { draftBounds = it.boundsInRoot() })
                        }
                    } else null,
                    onDelete = { onDelete(task) },
                    modifier = Modifier.zIndex(if (dragging) 1f else 0f).graphicsLayer {
                        translationY = when {
                            draggedId == null -> 0f
                            dragging && source != null -> dragCenter - source.center
                            else -> gapOffset
                        }
                    },
                    onDragStart = {
                        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == task.id }
                        if (pendingOrder == null && item != null) {
                            dragCenter = item.center
                            draggedId = task.id
                        }
                    },
                    onDrag = { delta ->
                        val item = dragSource
                        if (draggedId == task.id && item != null) {
                            val layout = listState.layoutInfo
                            val rows = layout.visibleItemsInfo.filter { it.key is Long }
                            val half = item.size / 2f
                            val top = maxOf(layout.viewportStartOffset, rows.first().offset) + half
                            val bottom = minOf(
                                layout.viewportEndOffset,
                                rows.last().offset + rows.last().size,
                            ) - half
                            dragCenter = (dragCenter + delta).coerceIn(
                                minOf(top, item.center),
                                maxOf(bottom, item.center),
                            )
                        }
                    },
                    onDragStop = {
                        if (draggedId == task.id) {
                            val target = dropTarget?.key as? Long
                            draggedId = null
                            if (target != null) moveTask(task.id, target)
                        }
                    },
                    onDragCancel = { draggedId = null },
                    onStep = { step ->
                        val index = tasks.indexOfFirst { it.id == task.id }
                        val target = tasks.getOrNull(index + step)
                        index >= 0 && target != null && moveTask(task.id, target.id)
                    },
                )
            }
            if (showAdd) {
                item(key = "draft") {
                    TaskDraft(
                        draft, { draft = it }, saving, finishDraft,
                        Modifier.onGloballyPositioned { draftBounds = it.boundsInRoot() },
                    )
                }
            }
        }
    }
}

private val LazyListItemInfo.center: Float
    get() = offset + size / 2f

@Composable
private fun ThemeMenu(theme: AppTheme, onThemeChange: (AppTheme) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) { Text("Theme") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            AppTheme.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    leadingIcon = { RadioButton(selected = theme == option, onClick = null) },
                    onClick = {
                        expanded = false
                        onThemeChange(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun TaskDraft(
    title: TextFieldValue,
    onTitleChange: (TextFieldValue) -> Unit,
    saving: Boolean,
    onFinish: () -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier.fillMaxWidth().taskRowSpacing(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(TaskCheckmarkSlot), contentAlignment = Alignment.CenterStart) {
            TaskCheckmark(done = false)
        }
        TaskTitleField(title, onTitleChange, saving, onFinish, Modifier.weight(1f))
    }
}

@Composable
private fun TaskTitleField(
    title: TextFieldValue,
    onTitleChange: (TextFieldValue) -> Unit,
    saving: Boolean,
    onFinish: () -> Unit,
    modifier: Modifier,
) {
    val focus = remember { FocusRequester() }
    val bringIntoView = remember { BringIntoViewRequester() }
    val keyboardInset = WindowInsets.ime.getBottom(LocalDensity.current)
    val keyboard = LocalSoftwareKeyboardController.current
    val ink = MaterialTheme.colorScheme.onBackground
    val style = MaterialTheme.typography.bodyLarge

    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    LaunchedEffect(keyboardInset) {
        if (keyboardInset > 0) bringIntoView.bringIntoView()
    }

    BasicTextField(
        value = title,
        onValueChange = onTitleChange,
        modifier = modifier.bringIntoViewRequester(bringIntoView).focusRequester(focus),
        readOnly = saving,
        singleLine = true,
        textStyle = style.copy(color = ink),
        cursorBrush = SolidColor(ink),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onFinish() }),
        decorationBox = { input ->
            Box {
                if (title.text.isEmpty()) {
                    Text("Task name", style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                input()
            }
        },
    )
}
