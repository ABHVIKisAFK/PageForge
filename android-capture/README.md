# PageForge Capture (Android companion)

This Android companion uses Android's official MediaProjection API. It does not use Shizuku to bypass screenshot restrictions or disable secure-window protections.

## Scope and limits

- Use only for documents you own or are authorised to capture and reproduce.
- Android displays its own screen-sharing consent prompt before each capture session.
- Secure windows may appear blank or black. The app does not attempt to bypass that.
- Capture samples the visible screen every 1.5 seconds and skips identical frames.
- The floating PageForge pill has an explicit **Extract** button to start and **Stop** button to end capture.
- Capture does not start automatically when the app or pill is enabled.
- Scrolling is manual. The companion does not automate scrolling or interact with other apps to advance protected or paid content.
- PNG files are saved to Pictures/PageForge/Captures/<session>/.

## Build

~~~bash
gradle -p android-capture assembleDebug
~~~

The APK is written to android-capture/app/build/outputs/apk/debug/app-debug.apk.

## Use

1. Install the debug APK.
2. Open PageForge Capture and confirm that you own the document or have permission to reproduce it.
3. Tap **Enable floating pill** and grant Android's display-over-other-apps permission.
4. Open the authorised document.
5. Tap **Extract** on the floating pill and accept Android's screen-capture prompt.
6. Scroll manually between pages.
7. Tap **Stop** on the floating pill.
8. Find images in Pictures/PageForge/Captures/.

After granting Termux shared-storage access, the folder is visible at:

~~~text
~/storage/pictures/PageForge/Captures/
~~~
