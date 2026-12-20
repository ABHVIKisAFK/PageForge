# PageForge

![PageForge app icon](icon/ic_launcher-web.png)

PageForge is an Android document workspace for capturing pages, extracting text, rebuilding documents and reading files with AI.

The project is built around the Android app. There is no separate desktop or command-line edition.

## What you can do

- **Capture pages:** use Android screen capture and the floating PageForge controls with a document you can access normally.
- **Recognise text:** import PDFs and images, run on-device text recognition, and use the hosted OCR service when needed.
- **Reconstruct documents:** turn recognised text into a clean, editable document and export the result.
- **Export text:** save extracted content as a TXT file.
- **Read PDFs:** browse documents saved by PageForge and open them in the built-in viewer.
- **Ask questions:** use the AI Reader to ask questions about a document.
- **Customise the app:** switch appearance, adjust text size and choose a TTF or OTF font.

## Android app

The current Android app version is **0.3.9** (version code 20).

PageForge keeps imported and generated documents on the device. OCR and AI features use separate services:

- On-device text recognition is available directly in the app.
- Hosted OCR uses the PageForge OCR service, with its configured fallback.
- The AI Reader uses the PageForge API. Service keys are kept on the server and are not bundled in the Android app.

Network-based features need an internet connection. Availability and recognition quality depend on the document, network and configured service.

## Get the app

Open the repository's **Actions** tab and select a successful **PageForge Android app** run. Download the `pageforge-capture-debug-apk` artifact from that run to test the current development build.

Debug builds are for testing. For a stable release, use the signed release workflow and follow the [Android release signing guide](android-capture/RELEASE_SIGNING.md). Do not disable Android security protections to install an app.

## Build from Android Studio

1. Open the `android-capture` folder as an Android project.
2. Allow Android Studio to sync the Gradle project.
3. Use a Java 17 toolchain and Android SDK 35.
4. Select the app configuration and build the debug APK.
5. The APK appears in the app module's debug output folder.

The [Android app guide](android-capture/README.md) covers the app workflows, permissions, saved files and known limits.

## Project layout

- `android-capture/` — Android application source, resources and release guide.
- `api/` and `lib/` — PageForge's hosted AI API.
- `cloudflare/` — hosted OCR worker used by the Android app.
- `docs/` — architecture, setup and troubleshooting notes.
- `tests/` — automated tests for the hosted JavaScript services.

## Privacy and responsible use

PageForge stores documents and exports locally unless a feature explicitly sends selected content to a hosted OCR or AI service. Review the service behaviour before sending sensitive documents.

Only capture or reproduce documents you own or are authorised to use. PageForge does not bypass DRM, subscriptions, secure-screen protections or other access controls.
