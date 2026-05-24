package com.doirme.workoutapp.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class WorkoutConfig(
  val prepSeconds: Int,
  val workSeconds: Int,
  val restSeconds: Int,
  val exercises: List<String>
)

data class ActiveSession(
  val currentExerciseIndex: Int,
  val phaseName: String,
  val timeRemainingSeconds: Int
)

interface WorkoutRepository {
  val config: StateFlow<WorkoutConfig>
  fun saveConfig(newConfig: WorkoutConfig)
  fun saveActiveSession(session: ActiveSession)
  fun loadActiveSession(): ActiveSession?
  fun clearActiveSession()
  fun resetExercisesToDefault()
  fun recordWorkoutCompletion()
  fun getCompletedWorkoutDates(): Set<String>
  fun saveNamedExerciseList(name: String, exercises: List<String>)
  fun getNamedExerciseLists(): Map<String, List<String>>
  fun deleteNamedExerciseList(name: String)
}

class SharedPreferencesWorkoutRepository(context: Context) : WorkoutRepository {
  private val sharedPreferences = context.getSharedPreferences("workout_preferences", Context.MODE_PRIVATE)

  private val defaultExercises = listOf(
    "Jumping Jacks",
    "Chaise / Chair",
    "Pompes / Push ups",
    "Crunch abdo",
    "Steps sur chaise",
    "Squats",
    "Triceps: dips sur chaise",
    "Planche",
    "Lever de genoux",
    "Fente",
    "Pompe et rotation",
    "Planche sur la droite",
    "Planche sur la gauche"
  )

  override fun resetExercisesToDefault() {
    val current = config.value
    saveConfig(current.copy(exercises = defaultExercises))
  }

  override fun recordWorkoutCompletion() {
    val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
    val today = sdf.format(java.util.Date())
    val completed = getCompletedWorkoutDates().toMutableSet()
    completed.add(today)
    sharedPreferences.edit().putStringSet("completed_workout_dates", completed).apply()
  }

  override fun getCompletedWorkoutDates(): Set<String> {
    return sharedPreferences.getStringSet("completed_workout_dates", emptySet()) ?: emptySet()
  }

  override fun saveNamedExerciseList(name: String, exercises: List<String>) {
    val keys = getSavedNamedListKeys().toMutableSet()
    keys.add(name)
    sharedPreferences.edit().apply {
      putStringSet("saved_named_lists_keys", keys)
      putString("named_list_prefix_$name", exercises.joinToString("|||"))
      apply()
    }
  }

  override fun getNamedExerciseLists(): Map<String, List<String>> {
    val keys = getSavedNamedListKeys()
    val result = mutableMapOf<String, List<String>>()
    for (key in keys) {
      val exerciseString = sharedPreferences.getString("named_list_prefix_$key", null)
      if (exerciseString != null) {
        val list = if (exerciseString.isEmpty()) emptyList() else exerciseString.split("|||")
        result[key] = list
      }
    }
    return result
  }

  override fun deleteNamedExerciseList(name: String) {
    val keys = getSavedNamedListKeys().toMutableSet()
    if (keys.remove(name)) {
      sharedPreferences.edit().apply {
        putStringSet("saved_named_lists_keys", keys)
        remove("named_list_prefix_$name")
        apply()
      }
    }
  }

  private fun getSavedNamedListKeys(): Set<String> {
    val keys = sharedPreferences.getStringSet("saved_named_lists_keys", null)
    if (keys == null) {
      // Pre-populate default templates
      val defaultTemplates = mapOf(
        "Full Body HIIT" to defaultExercises,
        "Abs & Core Focus" to listOf("Crunch abdo", "Planche", "Planche sur la droite", "Planche sur la gauche", "Lever de genoux"),
        "Cardio Blast" to listOf("Jumping Jacks", "Steps sur chaise", "Squats", "Lever de genoux", "Fente")
      )
      val templateNames = defaultTemplates.keys
      sharedPreferences.edit().apply {
        putStringSet("saved_named_lists_keys", templateNames)
        for ((name, list) in defaultTemplates) {
          putString("named_list_prefix_$name", list.joinToString("|||"))
        }
        apply()
      }
      return templateNames
    }
    return keys
  }

  private val _config = MutableStateFlow(loadConfig())
  override val config: StateFlow<WorkoutConfig> = _config

  private fun loadConfig(): WorkoutConfig {
    val prep = sharedPreferences.getInt("prep_seconds", 10)
    val work = sharedPreferences.getInt("work_seconds", 30)
    val rest = sharedPreferences.getInt("rest_seconds", 10)
    val exerciseString = sharedPreferences.getString("exercises_list", null)

    val exercises = if (exerciseString != null) {
      if (exerciseString.isEmpty()) emptyList() else exerciseString.split("|||")
    } else {
      defaultExercises
    }

    return WorkoutConfig(prep, work, rest, exercises)
  }

  override fun saveConfig(newConfig: WorkoutConfig) {
    sharedPreferences.edit().apply {
      putInt("prep_seconds", newConfig.prepSeconds)
      putInt("work_seconds", newConfig.workSeconds)
      putInt("rest_seconds", newConfig.restSeconds)
      putString("exercises_list", newConfig.exercises.joinToString("|||"))
      apply()
    }
    _config.value = newConfig
  }

  override fun saveActiveSession(session: ActiveSession) {
    sharedPreferences.edit().apply {
      putInt("active_exercise_index", session.currentExerciseIndex)
      putString("active_phase_name", session.phaseName)
      putInt("active_time_remaining", session.timeRemainingSeconds)
      putBoolean("has_active_session", true)
      apply()
    }
  }

  override fun loadActiveSession(): ActiveSession? {
    if (!sharedPreferences.getBoolean("has_active_session", false)) return null
    val index = sharedPreferences.getInt("active_exercise_index", 0)
    val phase = sharedPreferences.getString("active_phase_name", "PREPARATION") ?: "PREPARATION"
    val time = sharedPreferences.getInt("active_time_remaining", 10)
    return ActiveSession(index, phase, time)
  }

  override fun clearActiveSession() {
    sharedPreferences.edit().apply {
      remove("active_exercise_index")
      remove("active_phase_name")
      remove("active_time_remaining")
      putBoolean("has_active_session", false)
      apply()
    }
  }
}
