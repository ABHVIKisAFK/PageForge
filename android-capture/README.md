# PageForge Capture (Android companion)

This is a separate Android companion app for capturing visible screen content with Android's official MediaProjection API. It is not a Shizuku screenshot bypass and does not disable or work around secure-window protections.

## Scope and limits

- Use only for documents you own or are authorised to capture and reproduce.
- Android displays its own screen-sharing consent prompt before each capture session.
- Secure windows may appear blank or black. The app does not attempt to bypass that.
- The user scrolls manually in the document app. The service samples the visible screen at the selected interval and skips identical frames.
- Capture remains visible as an ongoing Android notification with a Stop action.
- PNG files are saved to Pictures/PageForge/Captures/<session>/.

This first version is timed sampling, not automatic page detection or automatic scrolling. Choose an interval that gives you time to scroll and let each page settle.

## Build

Open the android-capture directory in Android Studio, install Android SDK Platform 35, and build the app debug variant.

Command-line build, if Gradle 8.7 and Android SDK 35 are installed:

~~~bash
gradle -p android-capture assembleDebug
~~~

The APK is written to:

~~~text
android-capture/app/build/outputs/apk/debug/app-debug.apk
~~~

## Use

1. Install the debug APK on the Android device.
2. Open PageForge Capture and confirm that you own the document or have permission to reproduce it.
3. Choose a capture interval and tap Start.
4. Accept Android's screen-capture prompt.
5. Switch to the authorised document and scroll manually. Keep each page visible long enough for the chosen interval.
6. Stop using the persistent PageForge notification.
7. Find images in Pictures/PageForge/Captures/.

After granting Termux shared-storage access, the capture folder is visible at:

~~~text
~/storage/pictures/PageForge/Captures/
~~~

Combine a session folder into an image-preserving PDF with PageForge:

~~~bash
pageforge images-to-pdf "$HOME/storage/pictures/PageForge/Captures/SESSION_FOLDER" \
  --output "$HOME/storage/downloads/PageForge/captured-pages.pdf"
~~~

Replace SESSION_FOLDER with the timestamped folder name created by the app.
