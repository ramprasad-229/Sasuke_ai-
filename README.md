# SASUKE AI — Native Android starter

A Kotlin Android app built from scratch, with an offline-first foundation.

## Current features
- Native Android interface (no WebView)
- Basic offline commands: help, time, date, calculator
- Voice input using Android speech recognition
- Text-to-speech engine initialized
- Notes and tasks saved locally with SharedPreferences
- GitHub Actions workflow to build a debug APK

## Build an APK on GitHub
1. Upload the contents of this project into the root of your `Sasuke_ai-` repository.
2. Open the **Actions** tab.
3. Select **Build SASUKE AI APK** and tap **Run workflow**, or push a commit to `main`.
4. Open the completed workflow run.
5. Under **Artifacts**, download `SASUKE-AI-debug-apk`.
6. Extract the ZIP and install `app-debug.apk` on your Android phone.

## Important limitations
This is the first native foundation, not a finished AI assistant. It does not yet include a connected AI model or always-on wake-word detection. Those will be added in later phases. Voice recognition availability depends on Android speech services and device settings.
