# Time Saver for Android

Android app that shows a five-second pause overlay when a selected app opens.

## Build APK

1. Open the **Actions** tab.
2. Select **Build Android APK**.
3. If no run appears, open the workflow and press **Run workflow**.
4. Wait for the build to finish.
5. Open the run and download the **Pause-debug-apk** artifact.

## First launch

1. Install the APK on your Android phone.
2. Open Time Saver and select the apps to pause.
3. Tap **Включить системную службу**.
4. In Android Accessibility settings, enable **Time Saver pause screen**.

## Current limitations

The pause overlay appears after Android switches to the selected app. This service does not prevent the app from launching before the overlay appears. The current version uses a fixed five-second pause and does not yet collect screen-time statistics. Test the behavior on your device before relying on it.
