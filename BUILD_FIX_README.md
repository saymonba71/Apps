# SMFTA Apps Build — Cloud Build Fix

This update adds the missing GitHub Actions workflow required by the app's Cloud Build feature and updates the GitHub source-push routine so the workflow is committed to the repository root (`.github/workflows/`) rather than incorrectly nested under `android/`.

## What changed

- Added `.github/workflows/smfta-android-build.yml` for Debug APK, signed Release APK, and signed Release AAB builds.
- The workflow uses JDK 17, Android SDK 35 / Build Tools 35.0.0, and Gradle 8.9 (compatible with Android Gradle Plugin 8.7.2 in this project).
- Added validation for the build inputs and required Android project files.
- Added artifact upload and failure diagnostic report upload.
- Updated the app's GitHub source-push code to place the workflow at the repository root so the app can find and dispatch it.
- Release signing keys are written only temporarily from GitHub Actions Secrets and removed after the job.

## Setup

1. Import this updated ZIP into SMFTA Apps Build.
2. Select the imported Android project, connect GitHub, and choose the target repository and branch.
3. Use **Push Source to GitHub**. The source files will be placed under `android/` and the workflow under `.github/workflows/` at the repository root.
4. Run **Debug APK** first. Debug builds do not need signing secrets.
5. For Release APK/AAB, add these four repository Actions secrets: `ANDROID_KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`.

`ANDROID_KEYSTORE_BASE64` must be the Base64 encoding of the release keystore file. Never commit the keystore or passwords to source control.

## Important verification note

The supplied ZIP did not include a GitHub Actions workflow, even though the app requires a workflow named `smfta-android-build.yml`. This was a definite integration gap and is corrected here. The original failed run's detailed compiler output was not included in the screenshot, and this environment cannot download Gradle/Android SDK packages, so a fresh Android compilation could not be executed here. Run the Debug APK workflow after pushing this update; if it still fails, download the full GitHub Actions log because it will now include Gradle stack traces and uploaded diagnostic reports.
