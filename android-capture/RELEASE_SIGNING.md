# PageForge Android release signing

The regular CI APK is a debug build. It is intended for development and can receive stronger Play Protect warnings when sideloaded. Do not disable Play Protect to install it.

For a stable release identity, create one private Android signing key and keep it safe. The same key must be used for every future direct-APK update. If it is lost, Android will not accept an update signed with a different key. Never commit the keystore or share its passwords in chat.

## Create the signing key

Use a trusted computer with Java's `keytool` installed. A parent/guardian can help manage the publishing account and private key.

~~~bash
keytool -genkeypair -v \
  -keystore pageforge-release.jks \
  -alias pageforge \
  -keyalg RSA -keysize 4096 -validity 10000
~~~

Choose a strong, unique keystore password and key password. Keep an encrypted offline backup of the `.jks` file. Do not upload it to the repository.

Create a Base64 copy for GitHub Actions:

- Linux: `base64 -w 0 pageforge-release.jks`
- macOS: `base64 pageforge-release.jks | tr -d '\\n'`

Add these repository Actions secrets under **Settings → Secrets and variables → Actions**:

- `ANDROID_KEYSTORE_BASE64`: the complete Base64 output
- `ANDROID_KEYSTORE_PASSWORD`: keystore password
- `ANDROID_KEY_ALIAS`: `pageforge` (or the alias you chose)
- `ANDROID_KEY_PASSWORD`: key password

Do not paste these values into an issue, chat, workflow file or commit.

## Build

Open **Actions → PageForge signed Android release → Run workflow**. A successful run uploads:

- `app-release.apk`: signed APK for direct installation
- `app-release.aab`: Android App Bundle for Google Play Console

The workflow verifies the APK and bundle signatures before publishing the artifacts.

## Important Play Protect notes

A stable release signature is better than a debug signature, but it does **not** guarantee that Play Protect will stop showing a warning. Google evaluates app reputation, distribution source, permissions and behaviour as well as signing identity. Never remove required security prompts, hide permissions, or instruct users to turn off Play Protect.

For the most trusted public distribution, use the Play Console internal-testing track and let Google Play deliver the app. A Play Store listing and Play App Signing require a Play Console developer account. Account ownership and the signing key should be managed by an eligible adult if the developer is under 18.

PageForge needs its overlay, accessibility and screen-capture capabilities for the user-initiated floating capture and scrolling features. Those permissions are disclosed in the app documentation and should remain transparent. Remove a permission only if the corresponding feature is also redesigned and tested without it.
