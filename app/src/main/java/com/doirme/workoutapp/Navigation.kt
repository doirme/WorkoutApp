package com.doirme.workoutapp

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.doirme.workoutapp.data.SharedPreferencesWorkoutRepository
import com.doirme.workoutapp.ui.setup.SetupScreen
import com.doirme.workoutapp.ui.setup.SetupViewModel
import com.doirme.workoutapp.ui.workout.ActiveWorkoutScreen
import com.doirme.workoutapp.ui.workout.WorkoutViewModel

@Composable
fun MainNavigation() {
  val context = LocalContext.current.applicationContext
  val repository = remember { SharedPreferencesWorkoutRepository(context) }

  val backStack = rememberNavBackStack(Setup)

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryDecorators = listOf(
      rememberSaveableStateHolderNavEntryDecorator(),
      rememberViewModelStoreNavEntryDecorator()
    ),
    entryProvider =
      entryProvider {
        entry<Setup> {
          val setupViewModel: SetupViewModel = viewModel { SetupViewModel(repository) }
          SetupScreen(
            viewModel = setupViewModel,
            onStartWorkout = { resume -> backStack.add(Workout(resume)) },
            modifier = Modifier.fillMaxSize()
          )
        }
        entry<Workout> { key ->
          val workoutViewModel: WorkoutViewModel = viewModel {
            WorkoutViewModel(repository, resumeSession = key.resume)
          }
          ActiveWorkoutScreen(
            viewModel = workoutViewModel,
            onExitWorkout = { backStack.removeLastOrNull() },
            modifier = Modifier.fillMaxSize()
          )
        }
      },
  )
}

