# SMFTA Apps Build — v2.1.0 rebuild notes

## Included in this rebuild

- Preserved the complete Android application source, Compose UI screens, data layer, import/build tools, tests, and GitHub integration from the supplied v2.0.1 source.
- Bumped the default generated-app version to 2.1.0 / version code 5.
- Improved secondary and muted text contrast for clearer reading on the dark UI.
- Hardened the GitHub Actions build workflow for Debug APK, Release APK, and Play Store AAB.
- Build output now uses plain console output and Gradle `--info`; the complete Gradle output is saved as `android/build-logs/gradle-build.log` and uploaded on failure so Kotlin compiler diagnostics are visible.
- Added explicit checks that the expected APK/AAB file was actually produced before the workflow reports success.
- Preserved the workflow-at-repository-root and Android-project-under-`android/` layout used by the app's GitHub source-push feature.

## Build

1. Import this ZIP into CTA APK BUILD.
2. Connect/select the GitHub repository and branch.
3. Push the source to GitHub.
4. Run **Debug APK** first. Debug build does not require signing secrets.
5. After a successful Debug build, configure the four repository Actions secrets for Release APK/AAB: `ANDROID_KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`.

## Verification status

- ZIP integrity and project structure were checked locally.
- XML files and the workflow YAML were syntax-checked where local parsers were available.
- A full Android/Gradle compilation could not be run in this environment because Gradle distribution and Android SDK/dependency downloads are unavailable here. Therefore this package is a source-level rebuild, not a claim that a fresh APK has already been compiled. The updated workflow will preserve the exact Kotlin compiler diagnostics as an artifact if a source compilation issue remains.
