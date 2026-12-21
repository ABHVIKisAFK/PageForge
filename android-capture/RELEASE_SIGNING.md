# PageForge Android release signing

PageForge publishes a signed Android APK for public installation. Debug APKs produced by ordinary CI jobs are for development and testing only; use the signed APK attached to a stable GitHub Release.

## Signing key

A single private Android signing key establishes the update identity for direct APK distribution. The same key must be used for every future update. If the key is lost or replaced, Android will not accept a normally installed copy as an update signed by the original key.

- Keep an encrypted offline backup of the `.jks` keystore.
- Never commit the keystore or share it in issues, chat, logs or workflow files.
- Do not expose keystore passwords or private signing material.
- Restrict access to the GitHub repository's Actions secrets.

## GitHub Actions secrets

Add these repository secrets under **Settings → Secrets and variables → Actions**:

- `ANDROID_KEYSTORE_BASE64`: Base64-encoded keystore file
- `ANDROID_KEYSTORE_PASSWORD`: keystore password
- `ANDROID_KEY_ALIAS`: alias stored in the keystore
- `ANDROID_KEY_PASSWORD`: private key password

The release workflow checks that all four secrets exist, restores the keystore in the runner's temporary directory, builds the release APK and verifies the APK signature before publishing.

## Publish a release

1. Update `versionName` and increment `versionCode` in `android-capture/app/build.gradle`.
2. Push the change to `main`.
3. Open **Actions → PageForge signed Android release** and select **Run workflow** on `main`.
4. Confirm the run succeeds.
5. Check the GitHub Release for the versioned APK and matching SHA-256 checksum.

The workflow derives the release tag, release title, APK filename and checksum filename from the Gradle version. It rejects a version whose tag already exists rather than silently replacing a published release.

## Verify the published APK

The workflow runs Android's `apksigner verify` and checks the APK's version before publication. Users can compare the downloaded APK's SHA-256 hash with the checksum file attached to the same release to detect corruption or a changed download.

A valid signature and matching checksum do not prove that an app is free of vulnerabilities or malware. They establish package integrity and signing identity only.

## Play Protect

A release signature does not guarantee that Google Play Protect will classify an APK as safe. Google may consider distribution source, app behaviour, permissions and reputation. Never tell users to disable Play Protect or bypass a security block. Investigate detections and use Google's review process where appropriate.

PageForge's overlay, Accessibility and screen-capture capabilities support its user-initiated capture and scrolling features. Keep their purpose clear to users. Remove a permission only if the corresponding feature is redesigned and tested without it.
