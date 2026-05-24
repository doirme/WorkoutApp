package com.doirme.workoutapp.ui.workout

import com.doirme.workoutapp.data.WorkoutConfig
import com.doirme.workoutapp.data.WorkoutRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutViewModelTest {

  private val testDispatcher = StandardTestDispatcher()

  private class FakeWorkoutRepository(
    override val config: StateFlow<WorkoutConfig>
  ) : WorkoutRepository {
    override fun saveConfig(newConfig: WorkoutConfig) {}
  }

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun testInitialState_isPreparation() = runTest(testDispatcher) {
    val config = WorkoutConfig(
      prepSeconds = 10,
      workSeconds = 30,
      restSeconds = 10,
      exercises = listOf("Exercise 1", "Exercise 2")
    )
    val repository = FakeWorkoutRepository(MutableStateFlow(config))
    val viewModel = WorkoutViewModel(repository)

    val state = viewModel.uiState.value
    assertEquals(WorkoutPhase.PREPARATION, state.phase)
    assertEquals(10, state.timeRemainingSeconds)
    assertEquals("Exercise 1", state.currentExerciseName)
  }

  @Test
  fun testTimerCountdown_transitionsToWork() = runTest(testDispatcher) {
    val config = WorkoutConfig(
      prepSeconds = 2,
      workSeconds = 10,
      restSeconds = 5,
      exercises = listOf("Exercise 1", "Exercise 2")
    )
    val repository = FakeWorkoutRepository(MutableStateFlow(config))
    val viewModel = WorkoutViewModel(repository)

    // Advance time by 2 seconds to finish Preparation phase
    testScheduler.advanceTimeBy(2000)
    // Run pending jobs
    testScheduler.runCurrent()

    val state = viewModel.uiState.value
    assertEquals(WorkoutPhase.WORK, state.phase)
    assertEquals("Exercise 1", state.currentExerciseName)
    assertEquals(10, state.timeRemainingSeconds)
  }

  @Test
  fun testPauseResume() = runTest(testDispatcher) {
    val config = WorkoutConfig(
      prepSeconds = 5,
      workSeconds = 10,
      restSeconds = 5,
      exercises = listOf("Exercise 1")
    )
    val repository = FakeWorkoutRepository(MutableStateFlow(config))
    val viewModel = WorkoutViewModel(repository)

    // Initially not paused
    assertEquals(false, viewModel.uiState.value.isPaused)

    // Toggle pause
    viewModel.togglePause()
    assertEquals(true, viewModel.uiState.value.isPaused)

    // Advance time by 2 seconds, timer should NOT count down
    testScheduler.advanceTimeBy(2000)
    testScheduler.runCurrent()
    println("DEBUG: after first advance, timeRemainingSeconds = ${viewModel.uiState.value.timeRemainingSeconds}")
    assertEquals(5, viewModel.uiState.value.timeRemainingSeconds)

    // Resume
    viewModel.togglePause()
    assertEquals(false, viewModel.uiState.value.isPaused)

    // Advance time by 2 seconds, timer should count down
    testScheduler.advanceTimeBy(2000)
    testScheduler.runCurrent()
    println("DEBUG: after second advance, timeRemainingSeconds = ${viewModel.uiState.value.timeRemainingSeconds}")
    assertEquals(3, viewModel.uiState.value.timeRemainingSeconds)
  }

  @Test
  fun testSkip() = runTest(testDispatcher) {
    val config = WorkoutConfig(
      prepSeconds = 5,
      workSeconds = 30,
      restSeconds = 10,
      exercises = listOf("Exercise 1", "Exercise 2")
    )
    val repository = FakeWorkoutRepository(MutableStateFlow(config))
    val viewModel = WorkoutViewModel(repository)

    // Skip Preparation -> should go directly to WORK of Exercise 1
    viewModel.skip()
    testScheduler.runCurrent()
    assertEquals(WorkoutPhase.WORK, viewModel.uiState.value.phase)
    assertEquals("Exercise 1", viewModel.uiState.value.currentExerciseName)
    assertEquals(30, viewModel.uiState.value.timeRemainingSeconds)

    // Skip WORK -> should go directly to REST
    viewModel.skip()
    testScheduler.runCurrent()
    assertEquals(WorkoutPhase.REST, viewModel.uiState.value.phase)
    assertEquals(10, viewModel.uiState.value.timeRemainingSeconds)
  }
}
