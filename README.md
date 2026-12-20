# Time Saver for Android

Native Android pause screen for selected apps. The project source is stored in `source.zip.b64.part-*`; the GitHub Actions workflow reconstructs the source archive and builds a debug APK.

## Build
Open Actions, select **Build Android APK**, then download the `Pause-debug-apk` artifact after a successful run.

## Important limitation
The AccessibilityService displays the pause overlay after Android switches to the selected app. It does not prevent the app from launching beforehand. Screen-time statistics are not connected yet. Test on your device before relying on it.