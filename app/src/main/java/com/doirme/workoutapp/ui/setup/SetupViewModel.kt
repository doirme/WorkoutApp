package com.doirme.workoutapp.ui.setup

import androidx.lifecycle.ViewModel
import com.doirme.workoutapp.data.WorkoutConfig
import com.doirme.workoutapp.data.WorkoutRepository
import kotlinx.coroutines.flow.StateFlow

class SetupViewModel(private val repository: WorkoutRepository) : ViewModel() {
  val config: StateFlow<WorkoutConfig> = repository.config

  fun hasSavedSession(): Boolean {
    return repository.loadActiveSession() != null
  }

  fun clearSavedSession() {
    repository.clearActiveSession()
  }

  fun updatePrepSeconds(seconds: Int) {
    val current = config.value
    repository.saveConfig(current.copy(prepSeconds = seconds.coerceIn(1, 300)))
  }

  fun updateWorkSeconds(seconds: Int) {
    val current = config.value
    repository.saveConfig(current.copy(workSeconds = seconds.coerceIn(1, 300)))
  }

  fun updateRestSeconds(seconds: Int) {
    val current = config.value
    repository.saveConfig(current.copy(restSeconds = seconds.coerceIn(0, 300)))
  }

  fun addExercise(name: String) {
    if (name.isBlank()) return
    val current = config.value
    val updatedList = current.exercises.toMutableList().apply { add(name.trim()) }
    repository.saveConfig(current.copy(exercises = updatedList))
  }

  fun deleteExercise(index: Int) {
    val current = config.value
    if (index !in current.exercises.indices) return
    val updatedList = current.exercises.toMutableList().apply { removeAt(index) }
    repository.saveConfig(current.copy(exercises = updatedList))
  }

  fun moveExercise(index: Int, up: Boolean) {
    val current = config.value
    val targetIndex = if (up) index - 1 else index + 1
    if (index !in current.exercises.indices || targetIndex !in current.exercises.indices) return

    val updatedList = current.exercises.toMutableList()
    val temp = updatedList[index]
    updatedList[index] = updatedList[targetIndex]
    updatedList[targetIndex] = temp
    repository.saveConfig(current.copy(exercises = updatedList))
  }

  fun updateExercise(index: Int, newName: String) {
    if (newName.isBlank()) return
    val current = config.value
    if (index !in current.exercises.indices) return
    val updatedList = current.exercises.toMutableList().apply { set(index, newName.trim()) }
    repository.saveConfig(current.copy(exercises = updatedList))
  }

  fun resetExercisesToDefault() {
    repository.resetExercisesToDefault()
  }

  fun getCompletedWorkoutDates(): Set<String> {
    return repository.getCompletedWorkoutDates()
  }

  fun getNamedExerciseLists(): Map<String, List<String>> {
    return repository.getNamedExerciseLists()
  }

  fun saveCurrentListAs(name: String) {
    if (name.isBlank()) return
    repository.saveNamedExerciseList(name.trim(), config.value.exercises)
  }

  fun deleteNamedList(name: String) {
    repository.deleteNamedExerciseList(name)
  }

  fun loadNamedList(name: String) {
    val templates = repository.getNamedExerciseLists()
    val exercises = templates[name] ?: return
    repository.saveConfig(config.value.copy(exercises = exercises))
  }
}
