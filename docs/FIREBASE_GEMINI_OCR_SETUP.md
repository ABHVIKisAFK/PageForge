# PageForge Gemini-only OCR setup

PageForge OCR sends each rendered PDF page or selected image directly to Google's cloud-hosted Gemini model through Firebase AI Logic. The APK contains no Gemini Developer API key. There is no ML Kit, Groq, or offline OCR fallback.

## One-time Firebase setup

1. Open Firebase Console and create or select the PageForge Firebase project.
2. Register an Android app with package name `com.pageforge.capture`.
3. Open **AI Services → AI Logic**, select **Get started**, and choose **Gemini Developer API**.
4. Download `google-services.json` and place it at `android-capture/app/google-services.json`.
5. Open **Security → App Check** and register the Android app.
6. For a debug APK, install it once and copy the Firebase App Check debug token from Logcat. Register that token in Firebase Console. Debug tokens are for development only.
7. For release builds, configure the Play Integrity provider for the app's signing certificate and distribution channel.
8. Rebuild and install PageForge.

Firebase AI Logic uses Google's managed service identity for Gemini Developer API authorization. Do not put a Gemini API key in the APK, source code, GitHub Actions logs, or Vercel environment.

## Implementation

The app uses `gemini-4-hydrogen` for visual transcription. Each PDF page is rendered and sent separately so page boundaries remain intact. Gemini errors stop extraction visibly; PageForge does not silently switch to another OCR engine.

The Google Services Gradle plugin is applied only when `google-services.json` exists, so CI can still compile the project before Firebase is connected. OCR will show a clear setup error until the configuration file is added.

## Usage and limits

Cloud OCR requires an internet connection. Gemini usage is subject to the Firebase project's quotas, rate limits, and any applicable pricing. The Firebase project owner controls quota and billing.
