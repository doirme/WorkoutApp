package com.doirme.workoutapp

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Setup : NavKey
@Serializable data class Workout(val resume: Boolean) : NavKey
