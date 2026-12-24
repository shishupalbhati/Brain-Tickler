package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.NudgeTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    ReminderWorker.createNotificationChannel(this)
    setContent {
      NudgeTheme {
        BrainTicklerApp()
      }
    }
  }
}

@Composable
private fun BrainTicklerApp(viewModel: ReminderViewModel = viewModel()) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val reminders by viewModel.reminders.collectAsStateWithLifecycle()
  val notes by viewModel.notes.collectAsStateWithLifecycle()

  val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
  val scope = rememberCoroutineScope()
  val haptic = LocalHapticFeedback.current

  var hasPermission by remember { mutableStateOf(ReminderWorker.hasNotificationPermission(context)) }
  var requestedOnce by rememberSaveable { mutableStateOf(false) }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    hasPermission = granted && ReminderWorker.hasNotificationPermission(context)
  }

  LaunchedEffect(Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPermission && !requestedOnce) {
      requestedOnce = true
      permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  DisposableEffect(lifecycleOwner, context) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        hasPermission = ReminderWorker.hasNotificationPermission(context)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  var showReminderSheet by rememberSaveable { mutableStateOf(false) }
  var editingGroupId by rememberSaveable { mutableStateOf<String?>(null) }
  var showNoteSheet by rememberSaveable { mutableStateOf(false) }
  var editingNoteId by rememberSaveable { mutableStateOf<String?>(null) }

  val isOnNotesTab = pagerState.currentPage == 1

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    floatingActionButton = {
      FloatingActionButton(
        onClick = {
          if (isOnNotesTab) {
            editingNoteId = null
            showNoteSheet = true
          } else {
            editingGroupId = null
            showReminderSheet = true
          }
        },
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        elevation = FloatingActionButtonDefaults.elevation(
          defaultElevation = 2.dp,
          pressedElevation = 4.dp,
        ),
        modifier = Modifier
          .size(60.dp)
          .testTag("add_reminder_fab"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Add,
          contentDescription = stringResource(
            if (isOnNotesTab) R.string.cd_add_note else R.string.cd_add_reminder
          ),
          modifier = Modifier.size(26.dp),
        )
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 600.dp),
      ) {
        // Large bold app heading above the floating pill capsule tabs
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.headlineLarge,
          color = MaterialTheme.colorScheme.onBackground,
          modifier = Modifier
            .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 16.dp)
            .testTag("app_heading"),
        )

        SlidingPillTabs(
          labels = listOf(
            stringResource(R.string.tab_reminders),
            stringResource(R.string.tab_notes),
          ),
          pageProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
            .coerceIn(0f, 1f),
          onTabSelected = { index ->
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            scope.launch {
              pagerState.animateScrollToPage(
                page = index,
                animationSpec = spring(
                  dampingRatio = Spring.DampingRatioLowBouncy,
                  stiffness = Spring.StiffnessMediumLow,
                ),
              )
            }
          },
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 14.dp),
        )

        HorizontalPager(
          state = pagerState,
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .testTag("main_pager"),
        ) { page ->
          when (page) {
            0 -> RemindersPage(
              reminders = reminders,
              hasPermission = hasPermission,
              useSettingsLabel = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                (requestedOnce && !(context as? ComponentActivity)?.let {
                  ActivityCompat.shouldShowRequestPermissionRationale(
                    it,
                    Manifest.permission.POST_NOTIFICATIONS,
                  )
                }.orFalse()),
              onPermissionAction = {
                val activity = context as? ComponentActivity
                val shouldRationale = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                  activity != null &&
                  ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.POST_NOTIFICATIONS,
                  )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                  (shouldRationale || !requestedOnce)
                ) {
                  requestedOnce = true
                  permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                  openNotificationSettings(context)
                }
              },
              onEdit = { group ->
                editingGroupId = group.id
                showReminderSheet = true
              },
              onToggle = { id, enabled ->
                viewModel.setEnabled(id, enabled)
              },
            )
            1 -> NotesPage(
              notes = notes,
              onEdit = { note ->
                editingNoteId = note.id
                showNoteSheet = true
              },
              onDelete = { note ->
                viewModel.deleteNote(note.id)
              },
            )
          }
        }
      }
    }
  }

  if (showReminderSheet) {
    val currentEdit = editingGroupId?.let { id -> reminders.firstOrNull { it.id == id } }
    ReminderEditorSheet(
      initial = currentEdit,
      onDismiss = { showReminderSheet = false },
      onSave = { updated ->
        viewModel.save(updated)
        showReminderSheet = false
      },
      onDelete = { id ->
        viewModel.delete(id)
        showReminderSheet = false
      },
    )
  }

  if (showNoteSheet) {
    val currentNote = editingNoteId?.let { id -> notes.firstOrNull { it.id == id } }
    NoteEditorSheet(
      initial = currentNote,
      onDismiss = { showNoteSheet = false },
      onSave = { updated ->
        viewModel.saveNote(updated)
        showNoteSheet = false
      },
    )
  }
}

@Composable
private fun SlidingPillTabs(
  labels: List<String>,
  pageProgress: Float,
  onTabSelected: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val selectedTextColor = MaterialTheme.colorScheme.onPrimary
  val unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
  val pillColor = MaterialTheme.colorScheme.primary

  Surface(
    modifier = modifier.height(54.dp),
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    shadowElevation = 0.dp,
  ) {
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(4.dp),
    ) {
      val tabWidthPx = constraints.maxWidth / labels.size.toFloat()
      val tabWidthDp = maxWidth / labels.size

      // Sliding orange pill that follows both swipe gestures and spring taps
      Box(
        modifier = Modifier
          .offset { IntOffset(x = (tabWidthPx * pageProgress).roundToInt(), y = 0) }
          .width(tabWidthDp)
          .fillMaxHeight()
          .clip(CircleShape)
          .background(pillColor),
      )

      Row(modifier = Modifier.fillMaxSize()) {
        labels.forEachIndexed { index, label ->
          val selectionFraction = (1f - kotlin.math.abs(pageProgress - index)).coerceIn(0f, 1f)
          val textColor = lerp(unselectedTextColor, selectedTextColor, selectionFraction)
          val interactionSource = remember { MutableInteractionSource() }

          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxHeight()
              .clip(CircleShape)
              .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { onTabSelected(index) },
              )
              .testTag("tab_${label.lowercase()}"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = label,
              style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selectionFraction > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
              ),
              color = textColor,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun RemindersPage(
  reminders: List<ReminderGroup>,
  hasPermission: Boolean,
  useSettingsLabel: Boolean,
  onPermissionAction: () -> Unit,
  onEdit: (ReminderGroup) -> Unit,
  onToggle: (String, Boolean) -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize()) {
    if (!hasPermission) {
      PermissionBanner(
        onAction = onPermissionAction,
        useSettingsLabel = useSettingsLabel,
      )
    }

    if (reminders.isEmpty()) {
      EmptyState(modifier = Modifier.fillMaxSize())
    } else {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .testTag("reminders_list"),
        contentPadding = PaddingValues(
          start = 20.dp,
          end = 20.dp,
          top = 8.dp,
          bottom = 112.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        items(items = reminders, key = { it.id }) { group ->
          ReminderRow(
            group = group,
            onClick = { onEdit(group) },
            onToggle = { enabled -> onToggle(group.id, enabled) },
          )
        }
      }
    }
  }
}

private fun Boolean?.orFalse(): Boolean = this ?: false

@Composable
private fun PermissionBanner(
  onAction: () -> Unit,
  useSettingsLabel: Boolean,
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 20.dp, vertical = 8.dp),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = stringResource(R.string.permission_denied_message),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )
      TextButton(
        onClick = onAction,
        modifier = Modifier.testTag("permission_action_button"),
      ) {
        Text(
          text = stringResource(
            if (useSettingsLabel) R.string.permission_settings else R.string.permission_allow
          ),
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
  Column(
    modifier = modifier
      .padding(horizontal = 32.dp)
      .testTag("empty_state"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.size(68.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = Icons.Outlined.Notifications,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(28.dp),
        )
      }
    }
    Spacer(modifier = Modifier.height(20.dp))
    Text(
      text = stringResource(R.string.empty_title),
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = stringResource(R.string.empty_subtitle),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(72.dp))
  }
}

@Composable
private fun ReminderRow(
  group: ReminderGroup,
  onClick: () -> Unit,
  onToggle: (Boolean) -> Unit,
) {
  val rowAlpha = if (group.enabled) 1f else 0.55f
  val toggleDescription = stringResource(R.string.cd_toggle_reminder, group.name)

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("reminder_row_${group.id}"),
    shape = RoundedCornerShape(22.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 0.dp,
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 20.dp, vertical = 18.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier
          .weight(1f)
          .padding(end = 16.dp)
          .alpha(rowAlpha),
      ) {
        Text(
          text = group.name,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        val subtitle = if (group.items.size > 1) {
          "${group.formattedFrequency()}  ·  ${group.items.size} items"
        } else {
          group.formattedFrequency()
        }
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Switch(
        checked = group.enabled,
        onCheckedChange = onToggle,
        colors = SwitchDefaults.colors(
          checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
          checkedTrackColor = MaterialTheme.colorScheme.primary,
          checkedBorderColor = MaterialTheme.colorScheme.primary,
          uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
          uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
          uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
          .semantics { contentDescription = toggleDescription }
          .testTag("reminder_switch_${group.id}"),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderEditorSheet(
  initial: ReminderGroup?,
  onDismiss: () -> Unit,
  onSave: (ReminderGroup) -> Unit,
  onDelete: (String) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var isCategory by remember { mutableStateOf(initial != null && !initial.isSingle) }
  var nameText by remember { mutableStateOf(initial?.name.orEmpty()) }
  var singleText by remember { mutableStateOf(initial?.items?.firstOrNull().orEmpty()) }
  val categoryItems = remember {
    mutableStateListOf<String>().apply {
      if (initial != null && !initial.isSingle) {
        addAll(initial.items)
      }
    }
  }
  var newItemDraft by remember { mutableStateOf("") }
  var editingItemIndex by remember { mutableStateOf<Int?>(null) }
  var editingItemDraft by remember { mutableStateOf("") }

  var intervalText by remember { mutableStateOf((initial?.intervalValue ?: 30).toString()) }
  var intervalUnit by remember { mutableStateOf(initial?.intervalUnit ?: IntervalUnit.MINUTES) }
  var showDeleteConfirm by remember { mutableStateOf(false) }

  val parsedInterval = intervalText.toIntOrNull()
  val intervalError = when {
    parsedInterval == null || parsedInterval < 1 -> stringResource(R.string.error_min_one)
    intervalUnit == IntervalUnit.MINUTES && parsedInterval < 15 ->
      stringResource(R.string.error_min_interval)
    else -> null
  }

  val effectiveCategoryItems = buildList {
    categoryItems.forEachIndexed { idx, value ->
      val resolved = if (idx == editingItemIndex) editingItemDraft.trim() else value.trim()
      if (resolved.isNotEmpty()) add(resolved)
    }
    val draft = newItemDraft.trim()
    if (draft.isNotEmpty()) add(draft)
  }

  val isFormValid = if (isCategory) {
    nameText.trim().isNotEmpty() && effectiveCategoryItems.isNotEmpty() && intervalError == null
  } else {
    singleText.trim().isNotEmpty() && intervalError == null
  }

  fun commitAddItem() {
    val trimmed = newItemDraft.trim()
    if (trimmed.isNotEmpty()) {
      categoryItems.add(trimmed)
      newItemDraft = ""
    }
  }

  fun commitEditItem() {
    val idx = editingItemIndex ?: return
    val trimmed = editingItemDraft.trim()
    if (idx in categoryItems.indices) {
      if (trimmed.isNotEmpty()) {
        categoryItems[idx] = trimmed
      } else {
        categoryItems.removeAt(idx)
      }
    }
    editingItemIndex = null
    editingItemDraft = ""
  }

  val fieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
  )

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .imePadding()
        .padding(horizontal = 24.dp)
        .padding(bottom = 24.dp),
    ) {
      Text(
        text = stringResource(
          if (initial == null) R.string.sheet_title_new else R.string.sheet_title_edit
        ),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )

      Spacer(modifier = Modifier.height(16.dp))

      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
          selected = !isCategory,
          onClick = {
            if (isCategory) {
              commitEditItem()
              val first = effectiveCategoryItems.firstOrNull() ?: nameText.trim()
              if (singleText.isBlank() && first.isNotBlank()) {
                singleText = first
              }
              isCategory = false
            }
          },
          shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
          colors = SegmentedButtonDefaults.colors(
            activeContainerColor = MaterialTheme.colorScheme.primary,
            activeContentColor = MaterialTheme.colorScheme.onPrimary,
            activeBorderColor = MaterialTheme.colorScheme.primary,
            inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
          ),
          modifier = Modifier.testTag("mode_single_button"),
        ) {
          Text(stringResource(R.string.mode_single))
        }
        SegmentedButton(
          selected = isCategory,
          onClick = {
            if (!isCategory) {
              val carried = singleText.trim()
              if (categoryItems.isEmpty() && carried.isNotEmpty()) {
                categoryItems.add(carried)
              }
              isCategory = true
            }
          },
          shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
          colors = SegmentedButtonDefaults.colors(
            activeContainerColor = MaterialTheme.colorScheme.primary,
            activeContentColor = MaterialTheme.colorScheme.onPrimary,
            activeBorderColor = MaterialTheme.colorScheme.primary,
            inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
          ),
          modifier = Modifier.testTag("mode_category_button"),
        ) {
          Text(stringResource(R.string.mode_category))
        }
      }

      Spacer(modifier = Modifier.height(20.dp))

      if (!isCategory) {
        OutlinedTextField(
          value = singleText,
          onValueChange = { singleText = it },
          label = { Text(stringResource(R.string.label_reminder_text)) },
          singleLine = false,
          maxLines = 3,
          shape = RoundedCornerShape(16.dp),
          colors = fieldColors,
          keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Next,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("single_text_input"),
        )
      } else {
        OutlinedTextField(
          value = nameText,
          onValueChange = { nameText = it },
          label = { Text(stringResource(R.string.label_category_name)) },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          colors = fieldColors,
          keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Next,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("category_name_input"),
        )

        Spacer(modifier = Modifier.height(18.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.label_items),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (initial != null && !initial.isSingle && categoryItems.size > 1) {
            val nextPosition = (initial.normalizedIndex() % categoryItems.size) + 1
            Text(
              text = stringResource(R.string.next_item_hint, nextPosition, categoryItems.size),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        categoryItems.forEachIndexed { index, itemText ->
          val isEditingThis = editingItemIndex == index
          val isNextDue = initial != null &&
            !initial.isSingle &&
            categoryItems.size > 1 &&
            index == (initial.normalizedIndex() % categoryItems.size)

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (isEditingThis) {
              OutlinedTextField(
                value = editingItemDraft,
                onValueChange = { editingItemDraft = it },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                keyboardOptions = KeyboardOptions(
                  capitalization = KeyboardCapitalization.Sentences,
                  imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { commitEditItem() }),
                modifier = Modifier
                  .weight(1f)
                  .testTag("edit_item_input_$index"),
              )
              IconButton(
                onClick = { commitEditItem() },
                modifier = Modifier.testTag("save_item_button_$index"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Check,
                  contentDescription = stringResource(R.string.cd_done_edit_item),
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
              }
            } else {
              Box(
                modifier = Modifier
                  .size(22.dp)
                  .clip(CircleShape),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "${index + 1}",
                  style = MaterialTheme.typography.labelMedium,
                  color = if (isNextDue) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                  },
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = itemText,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                  .weight(1f)
                  .clickable {
                    commitEditItem()
                    editingItemIndex = index
                    editingItemDraft = itemText
                  }
                  .padding(vertical = 12.dp),
              )
              IconButton(
                onClick = {
                  commitEditItem()
                  editingItemIndex = index
                  editingItemDraft = itemText
                },
                modifier = Modifier.testTag("edit_item_button_$index"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Edit,
                  contentDescription = stringResource(R.string.cd_edit_item),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(18.dp),
                )
              }
              IconButton(
                onClick = {
                  if (editingItemIndex == index) {
                    editingItemIndex = null
                    editingItemDraft = ""
                  } else if (editingItemIndex != null && index < editingItemIndex!!) {
                    editingItemIndex = editingItemIndex!! - 1
                  }
                  categoryItems.removeAt(index)
                },
                modifier = Modifier.testTag("delete_item_button_$index"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Delete,
                  contentDescription = stringResource(R.string.cd_delete_item),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = newItemDraft,
            onValueChange = { newItemDraft = it },
            placeholder = { Text(stringResource(R.string.label_new_item)) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = fieldColors,
            keyboardOptions = KeyboardOptions(
              capitalization = KeyboardCapitalization.Sentences,
              imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { commitAddItem() }),
            modifier = Modifier
              .weight(1f)
              .testTag("new_item_input"),
          )
          IconButton(
            onClick = { commitAddItem() },
            enabled = newItemDraft.trim().isNotEmpty(),
            modifier = Modifier.testTag("add_item_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = stringResource(R.string.cd_add_item),
              tint = if (newItemDraft.trim().isNotEmpty()) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
              },
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(22.dp))

      Text(
        text = stringResource(R.string.label_frequency),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(8.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedTextField(
          value = intervalText,
          onValueChange = { input ->
            if (input.length <= 4 && input.all { it.isDigit() }) {
              intervalText = input
            }
          },
          label = { Text(stringResource(R.string.label_amount)) },
          isError = intervalError != null,
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          colors = fieldColors,
          keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
          ),
          modifier = Modifier
            .width(104.dp)
            .testTag("interval_value_input"),
        )

        SingleChoiceSegmentedButtonRow(
          modifier = Modifier
            .weight(1f)
            .padding(top = 6.dp),
        ) {
          val units = listOf(
            IntervalUnit.MINUTES to R.string.unit_minutes,
            IntervalUnit.HOURS to R.string.unit_hours,
            IntervalUnit.DAYS to R.string.unit_days,
          )
          units.forEachIndexed { idx, (unit, labelRes) ->
            SegmentedButton(
              selected = intervalUnit == unit,
              onClick = {
                intervalUnit = unit
                val currentVal = intervalText.toIntOrNull() ?: 0
                if (unit != IntervalUnit.MINUTES && currentVal == 0) {
                  intervalText = "1"
                }
              },
              shape = SegmentedButtonDefaults.itemShape(index = idx, count = units.size),
              colors = SegmentedButtonDefaults.colors(
                activeContainerColor = MaterialTheme.colorScheme.primary,
                activeContentColor = MaterialTheme.colorScheme.onPrimary,
                activeBorderColor = MaterialTheme.colorScheme.primary,
                inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
              ),
              modifier = Modifier.testTag("unit_${unit.name.lowercase()}"),
            ) {
              Text(
                text = stringResource(labelRes),
                maxLines = 1,
              )
            }
          }
        }
      }

      if (intervalError != null) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = intervalError,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier
            .padding(start = 4.dp)
            .testTag("interval_error_text"),
        )
      }

      Spacer(modifier = Modifier.height(24.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (initial != null) {
          TextButton(
            onClick = { showDeleteConfirm = true },
            modifier = Modifier.testTag("delete_reminder_button"),
          ) {
            Text(
              text = stringResource(R.string.action_delete),
              color = MaterialTheme.colorScheme.error,
            )
          }
        }
        Spacer(modifier = Modifier.weight(1f))
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("cancel_button"),
        ) {
          Text(
            text = stringResource(R.string.action_cancel),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Button(
          onClick = {
            commitEditItem()
            val value = parsedInterval ?: return@Button
            if (isCategory) {
              val finalItems = buildList {
                categoryItems.forEach { if (it.isNotBlank()) add(it.trim()) }
                val draft = newItemDraft.trim()
                if (draft.isNotEmpty()) add(draft)
              }
              val finalName = nameText.trim()
              if (finalName.isEmpty() || finalItems.isEmpty()) return@Button
              val safeIndex = (initial?.currentIndex ?: 0) % finalItems.size
              onSave(
                ReminderGroup(
                  id = initial?.id ?: java.util.UUID.randomUUID().toString(),
                  name = finalName,
                  items = finalItems,
                  intervalValue = value,
                  intervalUnit = intervalUnit,
                  enabled = initial?.enabled ?: true,
                  currentIndex = safeIndex,
                )
              )
            } else {
              val text = singleText.trim()
              if (text.isEmpty()) return@Button
              onSave(
                ReminderGroup(
                  id = initial?.id ?: java.util.UUID.randomUUID().toString(),
                  name = text,
                  items = listOf(text),
                  intervalValue = value,
                  intervalUnit = intervalUnit,
                  enabled = initial?.enabled ?: true,
                  currentIndex = 0,
                )
              )
            }
          },
          enabled = isFormValid,
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
          modifier = Modifier.testTag("save_reminder_button"),
        ) {
          Text(stringResource(R.string.action_save))
        }
      }
    }
  }

  if (showDeleteConfirm && initial != null) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirm = false },
      containerColor = MaterialTheme.colorScheme.surface,
      title = { Text(stringResource(R.string.delete_confirm_title, initial.name)) },
      text = { Text(stringResource(R.string.delete_confirm_body)) },
      confirmButton = {
        TextButton(
          onClick = {
            showDeleteConfirm = false
            onDelete(initial.id)
          },
          modifier = Modifier.testTag("confirm_delete_button"),
        ) {
          Text(
            text = stringResource(R.string.action_delete),
            color = MaterialTheme.colorScheme.error,
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteConfirm = false }) {
          Text(
            text = stringResource(R.string.action_cancel),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      },
    )
  }
}

private fun openNotificationSettings(context: Context) {
  val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
      putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
  } else {
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
      data = Uri.fromParts("package", context.packageName, null)
    }
  }
  context.startActivity(intent)
}
