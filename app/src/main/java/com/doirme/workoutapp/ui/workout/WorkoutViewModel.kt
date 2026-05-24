package com.doirme.workoutapp.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doirme.workoutapp.data.ActiveSession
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
  data class PlayCountdownName(val exerciseName: String) : WorkoutEvent
  data class PlayCountdownNumber(val count: Int) : WorkoutEvent
  data object PlayTop : WorkoutEvent
  data object PlayHalfway : WorkoutEvent
  data object PlayRest : WorkoutEvent
  data object PlayComplete : WorkoutEvent
}

class WorkoutViewModel(
  private val repository: WorkoutRepository,
  private val resumeSession: Boolean = false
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
    val saved = if (resumeSession) repository.loadActiveSession() else null
    if (saved != null) {
      val phase = WorkoutPhase.valueOf(saved.phaseName)
      val index = saved.currentExerciseIndex
      val currentName = config.exercises.getOrNull(index) ?: ""
      val nextName = config.exercises.getOrNull(index + 1)
      val totalSecs = when (phase) {
        WorkoutPhase.PREPARATION -> config.prepSeconds
        WorkoutPhase.WORK -> config.workSeconds
        WorkoutPhase.REST -> config.restSeconds
        WorkoutPhase.COMPLETED -> 0
      }

      _uiState.value = WorkoutUiState(
        phase = phase,
        currentExerciseIndex = index,
        currentExerciseName = currentName,
        nextExerciseName = nextName,
        timeRemainingSeconds = saved.timeRemainingSeconds,
        totalPhaseDurationSeconds = totalSecs,
        isPaused = false
      )
      // Play initial announcements for resumed state if applicable
      if (phase == WorkoutPhase.PREPARATION) {
        _events.tryEmit(WorkoutEvent.AnnounceExercise(currentName))
      } else if (phase == WorkoutPhase.REST) {
        nextName?.let { _events.tryEmit(WorkoutEvent.AnnounceExercise(it)) }
      }
      startTimerLoop()
    } else {
      repository.clearActiveSession()
      startWorkout()
    }
  }

  private fun startWorkout() {
    if (config.prepSeconds > 0) {
      enterPrepPhase()
    } else {
      enterWorkPhase(0)
    }
    startTimerLoop()
  }

  private fun enterPrepPhase() {
    _uiState.value = _uiState.value.copy(
      phase = WorkoutPhase.PREPARATION,
      currentExerciseIndex = 0,
      currentExerciseName = config.exercises.firstOrNull() ?: "",
      nextExerciseName = config.exercises.getOrNull(1),
      timeRemainingSeconds = config.prepSeconds,
      totalPhaseDurationSeconds = config.prepSeconds,
      isPaused = false
    )
    _uiState.value.currentExerciseName.let {
      _events.tryEmit(WorkoutEvent.AnnounceExercise(it))
    }
  }

  private fun enterWorkPhase(index: Int) {
    val exercises = config.exercises
    if (index in exercises.indices) {
      _uiState.value = _uiState.value.copy(
        phase = WorkoutPhase.WORK,
        currentExerciseIndex = index,
        currentExerciseName = exercises[index],
        nextExerciseName = exercises.getOrNull(index + 1),
        timeRemainingSeconds = config.workSeconds,
        totalPhaseDurationSeconds = config.workSeconds,
        isPaused = false
      )
      _events.tryEmit(WorkoutEvent.PlayTop)
    } else {
      enterCompletedPhase()
    }
  }

  private fun enterRestPhase(currentIndex: Int) {
    val exercises = config.exercises
    val nextName = exercises.getOrNull(currentIndex + 1)
    _uiState.value = _uiState.value.copy(
      phase = WorkoutPhase.REST,
      currentExerciseIndex = currentIndex,
      nextExerciseName = nextName,
      timeRemainingSeconds = config.restSeconds,
      totalPhaseDurationSeconds = config.restSeconds,
      isPaused = false
    )
    _events.tryEmit(WorkoutEvent.PlayRest)
    nextName?.let {
      _events.tryEmit(WorkoutEvent.AnnounceExercise(it))
    }
  }

  private fun enterCompletedPhase() {
    _uiState.value = _uiState.value.copy(
      phase = WorkoutPhase.COMPLETED,
      timeRemainingSeconds = 0,
      totalPhaseDurationSeconds = 0,
      isPaused = false
    )
    repository.clearActiveSession()
    repository.recordWorkoutCompletion()
    _events.tryEmit(WorkoutEvent.PlayComplete)
  }

  private fun startTimerLoop() {
    timerJob?.cancel()
    timerJob = viewModelScope.launch {
      while (_uiState.value.phase != WorkoutPhase.COMPLETED) {
        delay(1000)
        if (!_uiState.value.isPaused) {
          val nextTime = _uiState.value.timeRemainingSeconds - 1
          if (nextTime >= 0) {
            _uiState.value = _uiState.value.copy(timeRemainingSeconds = nextTime)
            handleTickEffects(nextTime)
          }
          if (nextTime <= 0) {
            goToNextPhase()
          }
        }
      }
    }
  }

  private fun handleTickEffects(nextTime: Int) {
    val state = _uiState.value
    val halfwayMark = state.totalPhaseDurationSeconds / 2

    if (state.phase == WorkoutPhase.WORK) {
      if (nextTime == halfwayMark) {
        _events.tryEmit(WorkoutEvent.PlayHalfway)
      } else if (nextTime in 1..3) {
        _events.tryEmit(WorkoutEvent.PlayCountdownNumber(nextTime))
      }
    }

    if (state.phase == WorkoutPhase.PREPARATION || state.phase == WorkoutPhase.REST) {
      val upcomingExerciseName = if (state.phase == WorkoutPhase.PREPARATION) {
        state.currentExerciseName
      } else {
        state.nextExerciseName ?: ""
      }
      if (nextTime == 4) {
        _events.tryEmit(WorkoutEvent.PlayCountdownName(upcomingExerciseName))
      } else if (nextTime in 1..3) {
        _events.tryEmit(WorkoutEvent.PlayCountdownNumber(nextTime))
      }
    }
  }

  private fun goToNextPhase() {
    val state = _uiState.value
    val exercises = config.exercises

    when (state.phase) {
      WorkoutPhase.PREPARATION -> {
        enterWorkPhase(0)
      }
      WorkoutPhase.WORK -> {
        if (state.currentExerciseIndex < exercises.lastIndex) {
          if (config.restSeconds > 0) {
            enterRestPhase(state.currentExerciseIndex)
          } else {
            enterWorkPhase(state.currentExerciseIndex + 1)
          }
        } else {
          enterCompletedPhase()
        }
      }
      WorkoutPhase.REST -> {
        enterWorkPhase(state.currentExerciseIndex + 1)
      }
      WorkoutPhase.COMPLETED -> {}
    }
  }

  fun togglePause() {
    _uiState.value = _uiState.value.copy(isPaused = !_uiState.value.isPaused)
  }

  fun skip() {
    // Simply transition to the next phase synchronously in the state flow.
    // The active timer loop will pick it up on the next tick.
    goToNextPhase()
  }

  fun saveCurrentSession() {
    val state = _uiState.value
    if (state.phase == WorkoutPhase.COMPLETED) {
      repository.clearActiveSession()
    } else {
      repository.saveActiveSession(
        ActiveSession(
          currentExerciseIndex = state.currentExerciseIndex,
          phaseName = state.phase.name,
          timeRemainingSeconds = state.timeRemainingSeconds
        )
      )
    }
  }

  fun clearSavedSession() {
    repository.clearActiveSession()
  }

  fun restart() {
    repository.clearActiveSession()
    startWorkout()
  }

  override fun onCleared() {
    timerJob?.cancel()
    super.onCleared()
  }
}
