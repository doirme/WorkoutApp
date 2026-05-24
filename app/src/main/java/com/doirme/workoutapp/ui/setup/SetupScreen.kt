package com.doirme.workoutapp.ui.setup

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.doirme.workoutapp.data.WorkoutConfig
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
  viewModel: SetupViewModel,
  onStartWorkout: (resume: Boolean) -> Unit,
  modifier: Modifier = Modifier
) {
  val config by viewModel.config.collectAsState()
  var newExerciseName by remember { mutableStateOf("") }
  var editingIndex by remember { mutableStateOf<Int?>(null) }
  var editingName by remember { mutableStateOf("") }
  var showResumeDialog by remember { mutableStateOf(false) }

  // Listen to lifecycle state to refresh the completed dates set when navigating back to SetupScreen
  val lifecycleOwner = LocalLifecycleOwner.current
  val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
  
  val completedDates = remember(lifecycleState) {
    if (lifecycleState.isAtLeast(Lifecycle.State.RESUMED)) {
      viewModel.getCompletedWorkoutDates()
    } else {
      emptySet()
    }
  }

  // Manage saved templates map state
  var savedTemplatesMap by remember { mutableStateOf(emptyMap<String, List<String>>()) }
  fun refreshTemplates() {
    savedTemplatesMap = viewModel.getNamedExerciseLists()
  }

  LaunchedEffect(lifecycleState) {
    if (lifecycleState.isAtLeast(Lifecycle.State.RESUMED)) {
      refreshTemplates()
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("HIIT Workout Config") },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.primaryContainer,
          titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
      )
    },
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = {
          if (viewModel.hasSavedSession()) {
            showResumeDialog = true
          } else {
            onStartWorkout(false)
          }
        },
        icon = { Icon(Icons.Default.PlayArrow, contentDescription = "Start") },
        text = { Text("Start Workout") },
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary
      )
    },
    modifier = modifier
  ) { padding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      item {
        // Timing Controls Card (Collapsible, Collapsed by default)
        var expanded by remember { mutableStateOf(false) }
        Card(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Timings (Seconds)", style = MaterialTheme.typography.titleMedium)
              Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse" else "Expand"
              )
            }

            AnimatedVisibility(
              visible = expanded,
              enter = expandVertically() + fadeIn(),
              exit = shrinkVertically() + fadeOut()
            ) {
              Column {
                Spacer(modifier = Modifier.height(12.dp))
                TimingRow(
                  label = "Preparation",
                  value = config.prepSeconds,
                  onValueChange = { viewModel.updatePrepSeconds(it) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                TimingRow(
                  label = "Work duration",
                  value = config.workSeconds,
                  onValueChange = { viewModel.updateWorkSeconds(it) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                TimingRow(
                  label = "Rest duration",
                  value = config.restSeconds,
                  onValueChange = { viewModel.updateRestSeconds(it) }
                )
              }
            }
          }
        }
      }

      item {
        // Collapsible Motivational Calendar History (Collapsed by default)
        CalendarCard(completedDates = completedDates)
      }

      item {
        // Collapsible Saved Workout Templates (Collapsed by default)
        TemplatesCard(
          savedTemplates = savedTemplatesMap,
          onSaveTemplate = { name ->
            viewModel.saveCurrentListAs(name)
            refreshTemplates()
          },
          onLoadTemplate = { name ->
            viewModel.loadNamedList(name)
          },
          onDeleteTemplate = { name ->
            viewModel.deleteNamedList(name)
            refreshTemplates()
          }
        )
      }

      item {
        Column {
          // Exercises list header
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Exercises List (${config.exercises.size})", style = MaterialTheme.typography.titleMedium)
            TextButton(
              onClick = { viewModel.resetExercisesToDefault() }
            ) {
              Icon(Icons.Default.Refresh, contentDescription = "Reset to Default", modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Reset to Default", style = MaterialTheme.typography.labelLarge)
            }
          }
          Spacer(modifier = Modifier.height(8.dp))

          // Add exercise row
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            OutlinedTextField(
              value = newExerciseName,
              onValueChange = { newExerciseName = it },
              label = { Text("Add new exercise") },
              modifier = Modifier.weight(1f),
              singleLine = true
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
              onClick = {
                if (newExerciseName.isNotBlank()) {
                  viewModel.addExercise(newExerciseName)
                  newExerciseName = ""
                }
              },
              colors = IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
              )
            ) {
              Icon(Icons.Default.Add, contentDescription = "Add Exercise")
            }
          }
        }
      }

      // Lazy List of Exercises
      itemsIndexed(config.exercises) { index, exercise ->
        ExerciseListItem(
          index = index,
          name = exercise,
          isFirst = index == 0,
          isLast = index == config.exercises.lastIndex,
          onMoveUp = { viewModel.moveExercise(index, up = true) },
          onMoveDown = { viewModel.moveExercise(index, up = false) },
          onEdit = {
            editingIndex = index
            editingName = exercise
          },
          onDelete = { viewModel.deleteExercise(index) }
        )
      }

      // Bottom Spacer item to prevent FAB overlap
      item {
        Spacer(modifier = Modifier.height(72.dp))
      }
    }
  }

  // Edit dialog
  if (editingIndex != null) {
    AlertDialog(
      onDismissRequest = { editingIndex = null },
      title = { Text("Edit Exercise Name") },
      text = {
        OutlinedTextField(
          value = editingName,
          onValueChange = { editingName = it },
          singleLine = true
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            editingIndex?.let { index ->
              viewModel.updateExercise(index, editingName)
            }
            editingIndex = null
          }
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { editingIndex = null }) {
          Text("Cancel")
        }
      }
    )
  }

  // Resume Workout dialog
  if (showResumeDialog) {
    AlertDialog(
      onDismissRequest = { showResumeDialog = false },
      title = { Text("Incomplete Session Found") },
      text = { Text("Would you like to resume your previous workout session or start fresh from the beginning?") },
      confirmButton = {
        TextButton(
          onClick = {
            showResumeDialog = false
            onStartWorkout(true)
          }
        ) {
          Text("Resume")
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            showResumeDialog = false
            viewModel.clearSavedSession()
            onStartWorkout(false)
          }
        ) {
          Text("Start Fresh", color = MaterialTheme.colorScheme.error)
        }
      }
    )
  }
}

@Composable
fun TimingRow(label: String, value: Int, onValueChange: (Int) -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Text("$label: ${value}s", modifier = Modifier.width(120.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = { onValueChange(value - 5) }) {
        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Decrease by 5")
      }
      IconButton(onClick = { onValueChange(value - 1) }) {
        Icon(Icons.Default.ArrowBack, contentDescription = "Decrease by 1")
      }
      Text("$value", modifier = Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodyLarge)
      IconButton(onClick = { onValueChange(value + 1) }) {
        Icon(Icons.Default.ArrowForward, contentDescription = "Increase by 1")
      }
      IconButton(onClick = { onValueChange(value + 5) }) {
        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Increase by 5")
      }
    }
  }
}

@Composable
fun ExerciseListItem(
  index: Int,
  name: String,
  isFirst: Boolean,
  isLast: Boolean,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit
) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = "${index + 1}.",
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.width(28.dp)
      )
      Text(
        text = name,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.weight(1f)
      )

      // Up/Down reordering buttons
      IconButton(onClick = onMoveUp, enabled = !isFirst) {
        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move Up")
      }
      IconButton(onClick = onMoveDown, enabled = !isLast) {
        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move Down")
      }
      IconButton(onClick = onEdit) {
        Icon(Icons.Default.Edit, contentDescription = "Edit")
      }
      IconButton(onClick = onDelete) {
        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
      }
    }
  }
}

@Composable
fun CalendarCard(
  completedDates: Set<String>,
  modifier: Modifier = Modifier
) {
  var calendar by remember { mutableStateOf(Calendar.getInstance()) }
  val year = calendar.get(Calendar.YEAR)
  val month = calendar.get(Calendar.MONTH)
  var expanded by remember { mutableStateOf(false) } // Collapsed by default!

  val todayString = remember {
    java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
  }

  val monthName = remember(month) {
    Calendar.getInstance().apply { set(Calendar.MONTH, month) }
      .getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.getDefault()) ?: ""
  }

  val daysInMonth = remember(year, month) {
    getDaysInMonth(year, month)
  }

  Card(
    modifier = modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      // Month navigation header
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { expanded = !expanded },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("Workout History", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (expanded) {
            IconButton(
              onClick = {
                val newCal = calendar.clone() as Calendar
                newCal.add(Calendar.MONTH, -1)
                calendar = newCal
              }
            ) {
              Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Previous Month")
            }
            Text(
              text = "$monthName $year",
              style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
              modifier = Modifier.padding(horizontal = 8.dp)
            )
            IconButton(
              onClick = {
                val newCal = calendar.clone() as Calendar
                newCal.add(Calendar.MONTH, 1)
                calendar = newCal
              }
            ) {
              Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Next Month")
            }
          }
          Icon(
            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = if (expanded) "Collapse" else "Expand",
            modifier = Modifier.padding(start = 8.dp)
          )
        }
      }

      AnimatedVisibility(
        visible = expanded,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
      ) {
        Column {
          Spacer(modifier = Modifier.height(8.dp))

          // Day names header row
          val dayNames = listOf("M", "T", "W", "T", "F", "S", "S")
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            dayNames.forEach { name ->
              Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
              )
            }
          }

          Spacer(modifier = Modifier.height(4.dp))

          // Days grid
          val rows = daysInMonth.chunked(7)
          rows.forEach { week ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              week.forEach { day ->
                val hasCompleted = completedDates.contains(day.dateString)
                val isToday = day.dateString == todayString
                Box(
                  contentAlignment = Alignment.Center,
                  modifier = Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .padding(2.dp)
                ) {
                  if (hasCompleted) {
                    Surface(
                      shape = androidx.compose.foundation.shape.CircleShape,
                      color = Color(0xFF4CAF50),
                      border = if (isToday) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                      modifier = Modifier.fillMaxSize()
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Text(
                          text = "${day.dayOfMonth}",
                          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                          color = Color.White
                        )
                      }
                    }
                  } else if (isToday) {
                    Surface(
                      shape = androidx.compose.foundation.shape.CircleShape,
                      color = Color.Transparent,
                      border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                      modifier = Modifier.fillMaxSize()
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Text(
                          text = "${day.dayOfMonth}",
                          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                          color = MaterialTheme.colorScheme.primary
                        )
                      }
                    }
                  } else {
                    val textColor = if (day.isCurrentMonth) {
                      MaterialTheme.colorScheme.onSurface
                    } else {
                      MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    }
                    Text(
                      text = "${day.dayOfMonth}",
                      style = MaterialTheme.typography.bodyMedium,
                      color = textColor
                    )
                  }
                }
              }
            }
          }

          // Small Legend
          Spacer(modifier = Modifier.height(12.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
          ) {
            Box(
              modifier = Modifier
                .size(8.dp)
                .background(Color(0xFF4CAF50), shape = androidx.compose.foundation.shape.CircleShape)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "🏆 Workout Completed",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(16.dp))
            Box(
              modifier = Modifier
                .size(8.dp)
                .background(Color.Transparent, shape = androidx.compose.foundation.shape.CircleShape)
                .align(Alignment.CenterVertically)
            ) {
              Surface(
                shape = androidx.compose.foundation.shape.CircleShape,
                color = Color.Transparent,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxSize()
              ) {}
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Today",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    }
  }
}

@Composable
fun TemplatesCard(
  savedTemplates: Map<String, List<String>>,
  onSaveTemplate: (String) -> Unit,
  onLoadTemplate: (String) -> Unit,
  onDeleteTemplate: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  var expanded by remember { mutableStateOf(false) } // Collapsed by default!
  var newTemplateName by remember { mutableStateOf("") }

  Card(
    modifier = modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      // Header
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { expanded = !expanded },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("Saved Workout Templates", style = MaterialTheme.typography.titleMedium)
        Icon(
          imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
          contentDescription = if (expanded) "Collapse" else "Expand"
        )
      }

      AnimatedVisibility(
        visible = expanded,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
      ) {
        Column {
          Spacer(modifier = Modifier.height(12.dp))

          // Save current list row
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            OutlinedTextField(
              value = newTemplateName,
              onValueChange = { newTemplateName = it },
              label = { Text("Save current list as...") },
              modifier = Modifier.weight(1f),
              singleLine = true
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
              onClick = {
                if (newTemplateName.isNotBlank()) {
                  onSaveTemplate(newTemplateName)
                  newTemplateName = ""
                }
              },
              colors = IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
              )
            ) {
              Icon(Icons.Default.Done, contentDescription = "Save Template")
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          // Saved templates list
          if (savedTemplates.isEmpty()) {
            Text(
              text = "No saved templates yet.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
              modifier = Modifier.padding(vertical = 8.dp)
            )
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              savedTemplates.forEach { (name, list) ->
                Card(
                  modifier = Modifier.fillMaxWidth(),
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = name,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                      )
                      Text(
                        text = "${list.size} exercises",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                      )
                    }
                    Row {
                      IconButton(
                        onClick = { onLoadTemplate(name) }
                      ) {
                        Icon(
                          imageVector = Icons.Default.PlayArrow,
                          contentDescription = "Load Template",
                          tint = MaterialTheme.colorScheme.primary
                        )
                      }
                      IconButton(
                        onClick = { onDeleteTemplate(name) }
                      ) {
                        Icon(
                          imageVector = Icons.Default.Delete,
                          contentDescription = "Delete Template",
                          tint = MaterialTheme.colorScheme.error
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

// Simple data class for a calendar day
data class CalendarDay(
  val dayOfMonth: Int,
  val dateString: String, // "yyyy-MM-dd"
  val isCurrentMonth: Boolean
)

fun getDaysInMonth(year: Int, month: Int): List<CalendarDay> {
  val days = mutableListOf<CalendarDay>()
  
  val cal = Calendar.getInstance()
  cal.set(Calendar.YEAR, year)
  cal.set(Calendar.MONTH, month)
  cal.set(Calendar.DAY_OF_MONTH, 1)
  
  // Get the day of the week for the 1st of the month (1 = Sunday, 2 = Monday, etc.)
  // Adjust to start on Monday (Monday = 0, Tuesday = 1, ..., Sunday = 6)
  val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
  val prefixDays = if (firstDayOfWeek == Calendar.SUNDAY) 6 else firstDayOfWeek - 2
  
  // Add prefix days from the previous month
  val prevCal = cal.clone() as Calendar
  prevCal.add(Calendar.MONTH, -1)
  val maxDaysInPrevMonth = prevCal.getActualMaximum(Calendar.DAY_OF_MONTH)
  for (i in (maxDaysInPrevMonth - prefixDays + 1)..maxDaysInPrevMonth) {
    val dateStr = String.format(Locale.US, "%04d-%02d-%02d", prevCal.get(Calendar.YEAR), prevCal.get(Calendar.MONTH) + 1, i)
    days.add(CalendarDay(i, dateStr, false))
  }
  
  // Add days of the current month
  val maxDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
  for (i in 1..maxDays) {
    val dateStr = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, i)
    days.add(CalendarDay(i, dateStr, true))
  }
  
  // Add suffix days from the next month to fill the grid (multiple of 7, e.g. 35 or 42 days total)
  val nextCal = cal.clone() as Calendar
  nextCal.add(Calendar.MONTH, 1)
  val totalCells = if (days.size <= 35) 35 else 42
  val suffixDays = totalCells - days.size
  for (i in 1..suffixDays) {
    val dateStr = String.format(Locale.US, "%04d-%02d-%02d", nextCal.get(Calendar.YEAR), nextCal.get(Calendar.MONTH) + 1, i)
    days.add(CalendarDay(i, dateStr, false))
  }
  
  return days
}
