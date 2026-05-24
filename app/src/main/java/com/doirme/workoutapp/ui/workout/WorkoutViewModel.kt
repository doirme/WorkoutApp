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
  data class PlayCountdown(val count: Int, val exerciseName: String) : WorkoutEvent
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
      resumeWorkout(saved)
    } else {
      repository.clearActiveSession()
      startWorkout()
    }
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

        _events.tryEmit(WorkoutEvent.PlayTop)
        runCountdown()

        // 3. Rest Phase (if not the last exercise)
        if (index < exercises.lastIndex && config.restSeconds > 0) {
          _uiState.value = _uiState.value.copy(
            phase = WorkoutPhase.REST,
            timeRemainingSeconds = config.restSeconds,
            totalPhaseDurationSeconds = config.restSeconds
          )

          _events.tryEmit(WorkoutEvent.PlayRest)
          nextName?.let {
            _events.tryEmit(WorkoutEvent.AnnounceExercise(it))
          }
          runCountdown()
        }
      }

      completeWorkout()
    }
  }

  private fun resumeWorkout(saved: ActiveSession) {
    timerJob?.cancel()
    timerJob = viewModelScope.launch {
      val startPhase = WorkoutPhase.valueOf(saved.phaseName)
      val startIndex = saved.currentExerciseIndex
      val exercises = config.exercises

      if (startPhase == WorkoutPhase.PREPARATION) {
        _uiState.value.currentExerciseName.let {
          _events.tryEmit(WorkoutEvent.AnnounceExercise(it))
        }
        runCountdown()
        startExercise(0)
        return@launch
      }

      for (index in startIndex until exercises.size) {
        val currentName = exercises[index]
        val nextName = exercises.getOrNull(index + 1)

        if (index == startIndex && startPhase == WorkoutPhase.WORK) {
          _uiState.value = _uiState.value.copy(
            phase = WorkoutPhase.WORK,
            currentExerciseIndex = index,
            currentExerciseName = currentName,
            nextExerciseName = nextName
          )
          runCountdown()
        } else {
          _uiState.value = _uiState.value.copy(
            phase = WorkoutPhase.WORK,
            currentExerciseIndex = index,
            currentExerciseName = currentName,
            nextExerciseName = nextName,
            timeRemainingSeconds = config.workSeconds,
            totalPhaseDurationSeconds = config.workSeconds
          )
          _events.tryEmit(WorkoutEvent.PlayTop)
          runCountdown()
        }

        if (index < exercises.lastIndex && config.restSeconds > 0) {
          if (index == startIndex && startPhase == WorkoutPhase.REST) {
            _uiState.value = _uiState.value.copy(
              phase = WorkoutPhase.REST,
              currentExerciseIndex = index,
              nextExerciseName = nextName
            )
            nextName?.let {
              _events.tryEmit(WorkoutEvent.AnnounceExercise(it))
            }
            runCountdown()
          } else {
            _uiState.value = _uiState.value.copy(
              phase = WorkoutPhase.REST,
              currentExerciseIndex = index,
              nextExerciseName = nextName,
              timeRemainingSeconds = config.restSeconds,
              totalPhaseDurationSeconds = config.restSeconds
            )
            _events.tryEmit(WorkoutEvent.PlayRest)
            nextName?.let {
              _events.tryEmit(WorkoutEvent.AnnounceExercise(it))
            }
            runCountdown()
          }
        }
      }

      completeWorkout()
    }
  }

  private suspend fun runCountdown() {
    val halfwayMark = _uiState.value.totalPhaseDurationSeconds / 2

    while (_uiState.value.timeRemainingSeconds > 0) {
      delay(1000)

      if (!_uiState.value.isPaused) {
        val nextTime = _uiState.value.timeRemainingSeconds - 1
        _uiState.value = _uiState.value.copy(timeRemainingSeconds = nextTime)

        val state = _uiState.value
        if (state.phase == WorkoutPhase.WORK && nextTime == halfwayMark) {
          _events.tryEmit(WorkoutEvent.PlayHalfway)
        }

        if ((state.phase == WorkoutPhase.PREPARATION || state.phase == WorkoutPhase.REST) && nextTime in 1..3) {
          val upcomingExerciseName = if (state.phase == WorkoutPhase.PREPARATION) {
            state.currentExerciseName
          } else {
            state.nextExerciseName ?: ""
          }
          _events.tryEmit(WorkoutEvent.PlayCountdown(nextTime, upcomingExerciseName))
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
          startExercise(0)
        }
        WorkoutPhase.WORK -> {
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
    repository.clearActiveSession()
    _events.tryEmit(WorkoutEvent.PlayComplete)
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
    _uiState.value = WorkoutUiState(
      phase = WorkoutPhase.PREPARATION,
      currentExerciseIndex = 0,
      currentExerciseName = config.exercises.firstOrNull() ?: "",
      nextExerciseName = config.exercises.getOrNull(1),
      timeRemainingSeconds = config.prepSeconds,
      totalPhaseDurationSeconds = config.prepSeconds,
      isPaused = false
    )
    repository.clearActiveSession()
    startWorkout()
  }

  override fun onCleared() {
    timerJob?.cancel()
    super.onCleared()
  }
}
