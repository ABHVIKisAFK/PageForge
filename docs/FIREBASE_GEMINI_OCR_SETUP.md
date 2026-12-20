# PageForge Gemini-only OCR setup

PageForge OCR uses Firebase AI Logic to send each rendered PDF page or selected image directly to Google's cloud-hosted Gemini model. The APK contains no Gemini Developer API key. There is no ML Kit, Groq, or offline OCR fallback.

## One-time project setup

1. Open the Firebase Console and create or select the Firebase project for PageForge.
2. Register an Android app with package name `com.pageforge.capture`.
3. In **AI Services → AI Logic**, choose **Get started** and select **Gemini Developer API** as the provider.
4. Download the Android `google-services.json` file and place it at:
   `android-capture/app/google-services.json`
5. In **Security → App Check**, register the Android app.
6. For a debug APK, install it once and copy the Firebase App Check debug token from Logcat. Register that token in the Firebase Console. Debug tokens are for development only.
7. For release builds, configure the Play Integrity provider for the app's signing certificate. If distributing outside Google Play, configure App Check's Play Integrity settings for that distribution channel.
8. Build and install the APK again.

Firebase AI Logic uses Google's managed service identity for Gemini Developer API authorization. Do not add a Gemini API key to the APK, source code, GitHub Actions logs, or Vercel environment.

## Build configuration

The Google Services Gradle plugin is applied only when `google-services.json` exists, so the repository can still compile in CI before the Firebase project file is supplied. Gemini OCR itself will show a clear setup error until the Firebase configuration is present.

The app uses `gemini-4-hydrogen` for visual transcription. Each PDF page is rendered to a bitmap and sent separately so page boundaries remain intact. Gemini errors stop extraction visibly; PageForge does not silently switch to another OCR engine.

## Cost and limits

Cloud OCR requires an internet connection. Gemini usage is subject to the selected Firebase project's quotas, rate limits, and any applicable pricing. The Firebase project owner controls the quota and billing.
