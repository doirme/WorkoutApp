package com.doirme.workoutapp.ui.workout

import com.doirme.workoutapp.data.ActiveSession
import com.doirme.workoutapp.data.WorkoutConfig
import com.doirme.workoutapp.data.WorkoutRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
    private var savedSession: ActiveSession? = null

    private val completedDates = mutableSetOf<String>()

    override fun saveConfig(newConfig: WorkoutConfig) {}

    override fun saveActiveSession(session: ActiveSession) {
      savedSession = session
    }

    override fun loadActiveSession(): ActiveSession? {
      return savedSession
    }

    override fun clearActiveSession() {
      savedSession = null
    }

    override fun resetExercisesToDefault() {}

    override fun recordWorkoutCompletion() {
      completedDates.add("2026-05-24")
    }

    override fun getCompletedWorkoutDates(): Set<String> {
      return completedDates
    }

    private val namedLists = mutableMapOf<String, List<String>>()

    override fun saveNamedExerciseList(name: String, exercises: List<String>) {
      namedLists[name] = exercises
    }

    override fun getNamedExerciseLists(): Map<String, List<String>> {
      return namedLists
    }

    override fun deleteNamedExerciseList(name: String) {
      namedLists.remove(name)
    }

    // Helper for setup in tests
    fun setSavedSession(session: ActiveSession) {
      savedSession = session
    }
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
    assertEquals(5, viewModel.uiState.value.timeRemainingSeconds)

    // Resume
    viewModel.togglePause()
    assertEquals(false, viewModel.uiState.value.isPaused)

    // Advance time by 2 seconds, timer should count down
    testScheduler.advanceTimeBy(2000)
    testScheduler.runCurrent()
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

  @Test
  fun testResumption_startsAtCorrectState() = runTest(testDispatcher) {
    val config = WorkoutConfig(
      prepSeconds = 5,
      workSeconds = 30,
      restSeconds = 10,
      exercises = listOf("Exercise 1", "Exercise 2", "Exercise 3")
    )
    val repository = FakeWorkoutRepository(MutableStateFlow(config))
    // Setup saved session mid-workout: Exercise index 1, WORK phase, 15 seconds remaining
    repository.setSavedSession(ActiveSession(1, "WORK", 15))

    val viewModel = WorkoutViewModel(repository, resumeSession = true)
    testScheduler.runCurrent()

    val state = viewModel.uiState.value
    assertEquals(WorkoutPhase.WORK, state.phase)
    assertEquals(1, state.currentExerciseIndex)
    assertEquals("Exercise 2", state.currentExerciseName)
    assertEquals(15, state.timeRemainingSeconds)
  }

  @Test
  fun testCountdownEvents_emittedDuringPrep() = runTest(testDispatcher) {
    val config = WorkoutConfig(
      prepSeconds = 5,
      workSeconds = 10,
      restSeconds = 5,
      exercises = listOf("Exercise 1")
    )
    val repository = FakeWorkoutRepository(MutableStateFlow(config))
    val viewModel = WorkoutViewModel(repository)

    val collectedEvents = mutableListOf<WorkoutEvent>()
    val collectJob = launch {
      viewModel.events.collect { collectedEvents.add(it) }
    }

    // Run first 2 seconds, remaining goes 5 -> 4 -> 3
    testScheduler.advanceTimeBy(2000)
    testScheduler.runCurrent()

    // 4 seconds remaining should emit PlayCountdownName
    val nameEvents = collectedEvents.filterIsInstance<WorkoutEvent.PlayCountdownName>()
    assertEquals(1, nameEvents.size)
    assertEquals("Exercise 1", nameEvents[0].exerciseName)

    // 3 seconds remaining should emit PlayCountdownNumber(3)
    val numberEvents = collectedEvents.filterIsInstance<WorkoutEvent.PlayCountdownNumber>()
    assertEquals(1, numberEvents.size)
    assertEquals(3, numberEvents[0].count)

    collectJob.cancel()
  }

  @Test
  fun testCountdownEvents_emittedDuringWork() = runTest(testDispatcher) {
    val config = WorkoutConfig(
      prepSeconds = 0,
      workSeconds = 10,
      restSeconds = 5,
      exercises = listOf("Exercise 1")
    )
    val repository = FakeWorkoutRepository(MutableStateFlow(config))
    val viewModel = WorkoutViewModel(repository)

    val collectedEvents = mutableListOf<WorkoutEvent>()
    val collectJob = launch {
      viewModel.events.collect { collectedEvents.add(it) }
    }

    // Run first 7 seconds, remaining goes 10 -> 9 -> 8 -> 7 -> 6 -> 5 -> 4 -> 3
    testScheduler.advanceTimeBy(7000)
    testScheduler.runCurrent()

    // 3 seconds remaining should emit PlayCountdownNumber(3)
    val numberEvents = collectedEvents.filterIsInstance<WorkoutEvent.PlayCountdownNumber>()
    assertEquals(1, numberEvents.size)
    assertEquals(3, numberEvents[0].count)

    collectJob.cancel()
  }
}
