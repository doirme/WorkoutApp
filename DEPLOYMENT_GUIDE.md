# Deployment and Testing Guide - WorkoutApp

This guide explains how to compile, test, run, and verify the HIIT Workout feature on your Windows 11 system.

## Prerequisites

1. **Java JDK 17:** Successfully installed on your machine at `C:\Program Files\Eclipse Adoptium\jdk-17.0.19.10-hotspot`.
2. **Android SDK & Build-Tools:** Configured at `C:\Users\axelc\AppData\Local\Android\Sdk`.
3. **Android CLI:** Configured at `C:\Users\axelc\AppData\AndroidCLI\android.exe`.

---

## 1. Environment Setup & Working Directory

First, open your terminal (PowerShell or CMD) and navigate to the project root directory where the `gradlew.bat` script is located:

```powershell
cd C:\Users\axelc\.gemini\antigravity\worktrees\WorkoutApp\init-android-workout-repo
```

Then, since Java is not in your global system `PATH`, you must set `JAVA_HOME` and update the session `Path` in your terminal before compiling or running Gradle commands:

### In PowerShell:
```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.19.10-hotspot"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
```

### In CMD:
```cmd
set JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-17.0.19.10-hotspot
set Path=%JAVA_HOME%\bin;%Path%
```

---

## 2. Compile and Build

To compile the application and generate the Debug APK, run the following Gradle wrapper command (after setting up the environment variables above):

```powershell
.\gradlew.bat assembleDebug
```

Upon success, the generated APK will be available at:
`app\build\outputs\apk\debug\app-debug.apk`

---

## 3. Run Unit Tests

To run the automated unit tests verifying the HIIT timer state machine transitions, pause/resume, and skip functions:

```powershell
.\gradlew.bat test
```

Test reports are generated at:
`app\build\reports\tests\testDebugUnitTest\index.html`

---

## 4. Run the App on Emulator/Device

You can deploy the app to an emulator or physical device using either the Android CLI tool or Android Studio.

### Using Android CLI:

1. **List Available Emulators (AVDs):**
   ```powershell
   & C:\Users\axelc\AppData\AndroidCLI\android.exe emulator list
   ```
2. **Start an Emulator:**
   ```powershell
   & C:\Users\axelc\AppData\AndroidCLI\android.exe emulator start <emulator-name>
   ```
3. **Run/Install the Application:**
   Once an emulator is active or a physical device is connected via USB with Developer Mode (USB Debugging) enabled, specify the path to the built APK:
   ```powershell
   & C:\Users\axelc\AppData\AndroidCLI\android.exe run --apks app\build\outputs\apk\debug\app-debug.apk
   ```

### Using Android Studio:
1. Open the project root folder `init-android-workout-repo` in Android Studio.
2. Select the `app` configuration.
3. Select your target device/emulator and click the green **Run** button (or press `Shift + F10`).

---

## 5. Verification Checklist (How to Test the HIIT Features)

When the app launches, perform these manual tests to verify the HIIT implementation:

1. **Setup Screen (Home):**
   - Verify the default list of 13 exercises is loaded (Jumping Jacks, Chaise, etc.).
   - Edit an exercise name using the **Edit** (pencil) icon.
   - Reorder exercises using the **Up/Down** arrow buttons.
   - Delete an exercise using the **Delete** (red trashcan) icon.
   - Add a new exercise by typing a name and clicking the **+** button.
   - Increase or decrease Preparation, Work, or Rest times using the `+/-` buttons.
   - Click **Start Workout** to transition to the session. If a saved incomplete session is detected, verify a dialog pops up: *"Incomplete Session Found. Would you like to resume your previous workout session or start fresh?"*
     - Select **Resume** to verify it loads your saved exercise index and starts exactly where you left off.
     - Select **Start Fresh** to verify it wipes the progress and starts a clean session.

2. **Active Workout Screen:**
   - **Preparation Phase (Get Ready):**
     - Verify the interface is themed in **Blue/Teal**.
     - Verify the countdown starts from the prep duration.
     - Verify that Text-to-Speech (TTS) immediately announces: *"Next exercise: [Exercise Name]"*.
     - Verify that during the last 3 seconds of prep, TTS counts down: *"[Exercise Name] starts in 3... 2... 1..."*.
   - **Work Phase:**
     - Verify the background transitions to **Orange/Red** when the countdown hits 0.
     - Verify TTS announces **"Top!"** at the start of the exercise.
     - Verify that when the timer reaches halfway (e.g. 15s remaining for a 30s duration), TTS announces **"Halfway!"**.
   - **Rest Phase:**
     - When the work timer hits 0, verify the interface transitions to **Mint Green**.
     - Verify TTS announces **"Rest!"** and then counts down the last 3 seconds of the rest phase announcing the next exercise.
   - **Controls & Quit Saving:**
     - Press **Pause** (circular pause button). Verify the countdown pauses and TTS does not speak.
     - Press **Play** (circular play button). Verify the countdown resumes.
     - Press **Skip** (next track button). Verify the app skips the current phase.
     - Press the **Back/Close** button (`X` at the top left). Verify a confirmation dialog appears: *"Are you sure you want to stop the workout? Your current progress will be saved so you can resume later."*
     - Tap **Quit**. Verify you are returned to the Setup screen. (To test resumption: click "Start Workout" again to verify the resume prompt appears).
   - **Completion Screen:**
     - After the last exercise, verify that the screen displays a celebratory congratulations UI: *"🏆 CONGRATULATIONS! 🏆 You Crushed Your HIIT Workout! 🎉💪🔥"*
     - Verify TTS announces a highly motivating message: *"Congratulations! You have completed your workout. You crushed it! Well done!"*
     - Verify you can click **Restart** (refresh button) to start the workout again.
