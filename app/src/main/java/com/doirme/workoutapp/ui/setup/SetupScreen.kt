package com.doirme.workoutapp.ui.setup

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.doirme.workoutapp.data.WorkoutConfig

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
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .padding(16.dp)
    ) {
      // Timing Controls Card
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Text("Timings (Seconds)", style = MaterialTheme.typography.titleMedium)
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

      Spacer(modifier = Modifier.height(16.dp))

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

      Spacer(modifier = Modifier.height(8.dp))

      // Exercises LazyColumn
      LazyColumn(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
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
