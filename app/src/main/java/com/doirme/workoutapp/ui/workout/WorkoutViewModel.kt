package com.doirme.workoutapp.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doirme.workoutapp.data.WorkoutConfig
import com.doirme.workoutapp.data.WorkoutRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class WorkoutPhase {
  PREPARATION,
  WORK,
  REST,
  COMPLETED
}

data class WorkoutUiState(
  val phase: WorkoutPhase = WorkoutPhase.PREPARATION,
  val currentExerciseIndex: Int = 0,
  val currentExerciseName: String = "",
  val nextExerciseName: String? = null,
  val timeRemainingSeconds: Int = 10,
  val totalPhaseDurationSeconds: Int = 10,
  val isPaused: Boolean = false
)

sealed interface WorkoutEvent {
  data class AnnounceExercise(val name: String) : WorkoutEvent
  data object PlayTop : WorkoutEvent
  data object PlayHalfway : WorkoutEvent
  data object PlayRest : WorkoutEvent
  data object PlayComplete : WorkoutEvent
}

class WorkoutViewModel(
  private val repository: WorkoutRepository
) : ViewModel() {

  private val config: WorkoutConfig = repository.config.value

  private val _uiState = MutableStateFlow(
    WorkoutUiState(
      phase = WorkoutPhase.PREPARATION,
      currentExerciseIndex = 0,
      currentExerciseName = config.exercises.firstOrNull() ?: "",
      nextExerciseName = config.exercises.getOrNull(1),
      timeRemainingSeconds = config.prepSeconds,
      totalPhaseDurationSeconds = config.prepSeconds,
      isPaused = false
    )
  )
  val uiState: StateFlow<WorkoutUiState> = _uiState.asStateFlow()

  private val _events = MutableSharedFlow<WorkoutEvent>(extraBufferCapacity = 64)
  val events: SharedFlow<WorkoutEvent> = _events.asSharedFlow()

  private var timerJob: Job? = null

  init {
    startWorkout()
  }

  private fun startWorkout() {
    timerJob?.cancel()
    timerJob = viewModelScope.launch {
      // 1. Preparation Phase (Initial Countdown)
      if (config.prepSeconds > 0) {
        _uiState.value = _uiState.value.copy(
          phase = WorkoutPhase.PREPARATION,
          timeRemainingSeconds = config.prepSeconds,
          totalPhaseDurationSeconds = config.prepSeconds
        )
        // Announce the first exercise during prep
        _uiState.value.currentExerciseName.let {
          _events.tryEmit(WorkoutEvent.AnnounceExercise(it))
        }
        runCountdown()
      }

      // Loop through all exercises
      val exercises = config.exercises
      for (index in exercises.indices) {
        // Update current and next exercise
        val currentName = exercises[index]
        val nextName = exercises.getOrNull(index + 1)

        // 2. Work Phase
        _uiState.value = _uiState.value.copy(
          phase = WorkoutPhase.WORK,
          currentExerciseIndex = index,
          currentExerciseName = currentName,
          nextExerciseName = nextName,
          timeRemainingSeconds = config.workSeconds,
          totalPhaseDurationSeconds = config.workSeconds
        )

        // At start of work phase, trigger "Top!" signal
        _events.tryEmit(WorkoutEvent.PlayTop)
        runCountdown()

        // 3. Rest Phase (if not the last exercise)
        if (index < exercises.lastIndex && config.restSeconds > 0) {
          _uiState.value = _uiState.value.copy(
            phase = WorkoutPhase.REST,
            timeRemainingSeconds = config.restSeconds,
            totalPhaseDurationSeconds = config.restSeconds
          )

          // Play Rest signal and announce the next exercise
          _events.tryEmit(WorkoutEvent.PlayRest)
          nextName?.let {
            _events.tryEmit(WorkoutEvent.AnnounceExercise(it))
          }
          runCountdown()
        }
      }

      // 4. Completed Phase
      _uiState.value = _uiState.value.copy(
        phase = WorkoutPhase.COMPLETED,
        timeRemainingSeconds = 0,
        totalPhaseDurationSeconds = 0
      )
      _events.tryEmit(WorkoutEvent.PlayComplete)
    }
  }

  private suspend fun runCountdown() {
    val halfwayMark = _uiState.value.totalPhaseDurationSeconds / 2

    while (_uiState.value.timeRemainingSeconds > 0) {
      delay(1000)

      if (!_uiState.value.isPaused) {
        val nextTime = _uiState.value.timeRemainingSeconds - 1
        _uiState.value = _uiState.value.copy(timeRemainingSeconds = nextTime)

        // Signal halfway during work phase
        if (_uiState.value.phase == WorkoutPhase.WORK && nextTime == halfwayMark) {
          _events.tryEmit(WorkoutEvent.PlayHalfway)
        }
      }
    }
  }

  fun togglePause() {
    _uiState.value = _uiState.value.copy(isPaused = !_uiState.value.isPaused)
  }

  fun skip() {
    timerJob?.cancel()
    timerJob = viewModelScope.launch {
      val state = _uiState.value
      val exercises = config.exercises

      when (state.phase) {
        WorkoutPhase.PREPARATION -> {
          // Skip prep -> Start work of first exercise
          startExercise(0)
        }
        WorkoutPhase.WORK -> {
          // Skip work -> Start rest (or next exercise if rest is 0)
          if (state.currentExerciseIndex < exercises.lastIndex) {
            if (config.restSeconds > 0) {
              startRest(state.currentExerciseIndex)
            } else {
              startExercise(state.currentExerciseIndex + 1)
            }
          } else {
            completeWorkout()
          }
        }
        WorkoutPhase.REST -> {
          // Skip rest -> Start next exercise
          startExercise(state.currentExerciseIndex + 1)
        }
        WorkoutPhase.COMPLETED -> {}
      }
    }
  }

  private fun startExercise(index: Int) {
    timerJob?.cancel()
    timerJob = viewModelScope.launch {
      val exercises = config.exercises
      if (index in exercises.indices) {
        val currentName = exercises[index]
        val nextName = exercises.getOrNull(index + 1)

        for (i in index until exercises.size) {
          val activeName = exercises[i]
          val followingName = exercises.getOrNull(i + 1)

          _uiState.value = _uiState.value.copy(
            phase = WorkoutPhase.WORK,
            currentExerciseIndex = i,
            currentExerciseName = activeName,
            nextExerciseName = followingName,
            timeRemainingSeconds = config.workSeconds,
            totalPhaseDurationSeconds = config.workSeconds,
            isPaused = false
          )
          _events.tryEmit(WorkoutEvent.PlayTop)
          runCountdown()

          if (i < exercises.lastIndex && config.restSeconds > 0) {
            startRest(i)
            return@launch
          }
        }
        completeWorkout()
      } else {
        completeWorkout()
      }
    }
  }

  private fun startRest(currentIndex: Int) {
    timerJob?.cancel()
    timerJob = viewModelScope.launch {
      val exercises = config.exercises
      val nextName = exercises.getOrNull(currentIndex + 1)

      _uiState.value = _uiState.value.copy(
        phase = WorkoutPhase.REST,
        currentExerciseIndex = currentIndex,
        timeRemainingSeconds = config.restSeconds,
        totalPhaseDurationSeconds = config.restSeconds,
        isPaused = false
      )
      _events.tryEmit(WorkoutEvent.PlayRest)
      nextName?.let {
        _events.tryEmit(WorkoutEvent.AnnounceExercise(it))
      }
      runCountdown()

      startExercise(currentIndex + 1)
    }
  }

  private fun completeWorkout() {
    _uiState.value = _uiState.value.copy(
      phase = WorkoutPhase.COMPLETED,
      timeRemainingSeconds = 0,
      totalPhaseDurationSeconds = 0,
      isPaused = false
    )
    _events.tryEmit(WorkoutEvent.PlayComplete)
  }

  fun restart() {
    _uiState.value = WorkoutUiState(
      phase = WorkoutPhase.PREPARATION,
      currentExerciseIndex = 0,
      currentExerciseName = config.exercises.firstOrNull() ?: "",
      nextExerciseName = config.exercises.getOrNull(1),
      timeRemainingSeconds = config.prepSeconds,
      totalPhaseDurationSeconds = config.prepSeconds,
      isPaused = false
    )
    startWorkout()
  }

  override fun onCleared() {
    timerJob?.cancel()
    super.onCleared()
  }
}
