package com.doirme.workoutapp.ui.workout

import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveWorkoutScreen(
  viewModel: WorkoutViewModel,
  onExitWorkout: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val state by viewModel.uiState.collectAsState()

  // Initialize TextToSpeech
  var tts by remember { mutableStateOf<TextToSpeech?>(null) }
  var ttsReady by remember { mutableStateOf(false) }

  DisposableEffect(context) {
    val speech = TextToSpeech(context) { status ->
      if (status == TextToSpeech.SUCCESS) {
        ttsReady = true
      }
    }
    speech.language = Locale.getDefault()
    tts = speech

    onDispose {
      speech.stop()
      speech.shutdown()
    }
  }

  // Handle Speech Events
  LaunchedEffect(key1 = ttsReady) {
    if (ttsReady) {
      val localTts = tts
      if (localTts != null && state.phase == WorkoutPhase.PREPARATION && state.timeRemainingSeconds > 3) {
        localTts.speak(state.currentExerciseName, TextToSpeech.QUEUE_FLUSH, null, null)
      }

      viewModel.events.collect { event ->
        val localTts = tts ?: return@collect
        when (event) {
          is WorkoutEvent.AnnounceExercise -> {
            val prefix = if (state.phase == WorkoutPhase.PREPARATION) "" else "Next exercise: "
            localTts.speak("$prefix${event.name}", TextToSpeech.QUEUE_FLUSH, null, null)
          }
          is WorkoutEvent.PlayCountdownName -> {
            localTts.speak("${event.exerciseName} starts in", TextToSpeech.QUEUE_FLUSH, null, null)
          }
          is WorkoutEvent.PlayCountdownNumber -> {
            localTts.speak("${event.count}", TextToSpeech.QUEUE_FLUSH, null, null)
          }
          WorkoutEvent.PlayTop -> {
            localTts.speak("Top!", TextToSpeech.QUEUE_FLUSH, null, null)
          }
          WorkoutEvent.PlayHalfway -> {
            localTts.speak("Halfway!", TextToSpeech.QUEUE_FLUSH, null, null)
          }
          WorkoutEvent.PlayRest -> {
            localTts.speak("Stop! Rest!", TextToSpeech.QUEUE_FLUSH, null, null)
          }
          WorkoutEvent.PlayComplete -> {
            localTts.speak(
              "Congratulations! You have completed your workout. You crushed it! Well done!",
              TextToSpeech.QUEUE_FLUSH,
              null,
              null
            )
          }
        }
      }
    }
  }

  // Confirm Exit Dialog
  var showExitDialog by remember { mutableStateOf(false) }

  BackHandler {
    showExitDialog = true
  }

  if (showExitDialog) {
    AlertDialog(
      onDismissRequest = { showExitDialog = false },
      title = { Text("Quit Workout?") },
      text = { Text("Are you sure you want to stop the workout? Your current progress will be saved so you can resume later.") },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.saveCurrentSession() // Save progress before quitting!
            showExitDialog = false
            onExitWorkout()
          }
        ) {
          Text("Quit", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { showExitDialog = false }) {
          Text("Cancel")
        }
      }
    )
  }

  // Color theme mapping depending on phase
  val themeColor by animateColorAsState(
    targetValue = when (state.phase) {
      WorkoutPhase.PREPARATION -> MaterialTheme.colorScheme.primary
      WorkoutPhase.WORK -> MaterialTheme.colorScheme.error
      WorkoutPhase.REST -> MaterialTheme.colorScheme.tertiary
      WorkoutPhase.COMPLETED -> MaterialTheme.colorScheme.secondary
    },
    label = "Phase Color"
  )

  val phaseLabel = when (state.phase) {
    WorkoutPhase.PREPARATION -> "GET READY"
    WorkoutPhase.WORK -> "WORK"
    WorkoutPhase.REST -> "REST"
    WorkoutPhase.COMPLETED -> "FINISHED!"
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("HIIT Session") },
        navigationIcon = {
          IconButton(onClick = { showExitDialog = true }) {
            Icon(Icons.Default.Close, contentDescription = "Exit")
          }
        }
      )
    },
    modifier = modifier
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween
    ) {
      // Top status/progress header
      if (state.phase != WorkoutPhase.COMPLETED) {
        Text(
          text = "Exercise ${state.currentExerciseIndex + 1} of 13",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      } else {
        Text("")
      }

      // Middle Area: Giant circular countdown timer
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(280.dp)
          .padding(16.dp)
      ) {
        val totalSecs = if (state.totalPhaseDurationSeconds > 0) state.totalPhaseDurationSeconds else 1
        val progress = state.timeRemainingSeconds.toFloat() / totalSecs.toFloat()

        // Circular background track
        Canvas(modifier = Modifier.fillMaxSize()) {
          drawCircle(
            color = themeColor.copy(alpha = 0.15f),
            style = Stroke(width = 16.dp.toPx())
          )
        }

        // Circular progress indicator
        Canvas(modifier = Modifier.fillMaxSize()) {
          drawArc(
            color = themeColor,
            startAngle = -90f,
            sweepAngle = 360f * progress,
            useCenter = false,
            style = Stroke(width = 16.dp.toPx())
          )
        }

        // Timer content inside the circle
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center
        ) {
          Text(
            text = phaseLabel,
            style = MaterialTheme.typography.labelLarge.copy(
              fontWeight = FontWeight.Bold,
              letterSpacing = 2.sp
            ),
            color = themeColor
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "${state.timeRemainingSeconds}",
            style = MaterialTheme.typography.displayLarge.copy(
              fontSize = 72.sp,
              fontWeight = FontWeight.Black
            ),
            color = MaterialTheme.colorScheme.onSurface
          )
        }
      }

      // Bottom Area: Exercise descriptions & controls
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
      ) {
        if (state.phase != WorkoutPhase.COMPLETED) {
          Text(
            text = state.currentExerciseName,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
          )

          Spacer(modifier = Modifier.height(8.dp))

          val nextLabel = state.nextExerciseName?.let { "Next: $it" } ?: "Last Exercise!"
          Text(
            text = nextLabel,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
          )
        } else {
          Text(
            text = "🏆 CONGRATULATIONS! 🏆",
            style = MaterialTheme.typography.headlineMedium.copy(
              fontWeight = FontWeight.Black,
              fontSize = 30.sp
            ),
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = 8.dp)
          )
          Text(
            text = "You Crushed Your HIIT Workout! 🎉💪🔥",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "Completed all 13 exercises successfully. Keep up the amazing work!",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
          )
        }

        Spacer(modifier = Modifier.height(32.dp))

        // Timer controls row
        Row(
          horizontalArrangement = Arrangement.spacedBy(24.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          if (state.phase != WorkoutPhase.COMPLETED) {
            // Pause/Resume button
            Button(
              onClick = { viewModel.togglePause() },
              shape = CircleShape,
              colors = ButtonDefaults.buttonColors(
                containerColor = themeColor,
                contentColor = Color.White
              ),
              modifier = Modifier.size(64.dp)
            ) {
              if (state.isPaused) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Resume", modifier = Modifier.size(32.dp))
              } else {
                Icon(painterResource(android.R.drawable.ic_media_pause), contentDescription = "Pause", modifier = Modifier.size(32.dp))
              }
            }

            // Skip button
            FilledTonalButton(
              onClick = { viewModel.skip() },
              shape = CircleShape,
              modifier = Modifier.size(64.dp)
            ) {
              Icon(painterResource(android.R.drawable.ic_media_next), contentDescription = "Skip", modifier = Modifier.size(32.dp))
            }
          } else {
            // Restart button
            Button(
              onClick = { viewModel.restart() },
              shape = CircleShape,
              modifier = Modifier.size(64.dp)
            ) {
              Icon(Icons.Default.Refresh, contentDescription = "Restart", modifier = Modifier.size(32.dp))
            }
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }
}
