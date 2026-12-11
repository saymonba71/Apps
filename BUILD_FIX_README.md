# SMFTA Apps Build — v2.2.0 APK readiness notes

This branch makes the repository build a real, installable APK and fixes the
issues that made the previous build fail.

## Why the previous build failed

The failed GitHub Actions run (`Build Android APK`) stopped at **Setup Android
SDK**. The workflow used `android-actions/setup-android@v3` with *no* package
list and then called `sdkmanager` manually. On the current runner image that
combination fails before Gradle ever runs, so no APK was produced.

The app itself also requires a workflow named **`smfta-android-build.yml`**, and
that file did not exist in the repository at all — the app could never dispatch
a build.

## What was fixed

**Cloud build pipeline**

- Added `.github/workflows/smfta-android-build.yml` — the workflow the app
  dispatches. It accepts `build_type`, `app_name`, `package_name`,
  `version_name` and `version_code` inputs, installs SDK 35 + build-tools via
  `setup-android`'s `packages` input, and builds Debug APK, Release APK or
  Release AAB.
- Rewrote `.github/workflows/build-apk.yml` (this repo's own APK workflow) to use
  the same reliable SDK setup and to run unit tests before assembling.
- Removed the obsolete `main.yml` "Extract Android Project" workflow.
- Workflows now use the Gradle CLI installed by `gradle/actions/setup-gradle`
  (Gradle 8.9) so the project's custom wrapper script is no longer a build risk.
- Artifact collection fails loudly if Gradle produces no APK/AAB, and prints
  SHA-256 checksums into the run summary.

**Android project**

- Fixed a compile error in `MainViewModel` (`selectRepoAndLoadBranches` used
  `getOrElse` that returned `Unit` where a `Pair` was required).
- Fixed invalid regex escaping in `BuildConfigValidator`, `BrandingEngine` and
  the AI secret-redaction patterns.
- Added the missing `labelSmall`/`bodySmall`/`labelLarge` text styles that
  screens referenced.
- Fixed the AI Fixer queue shadowing bug and added build-config validation
  before queueing.
- Added a dark launcher/window theme, a full adaptive icon set, and a proper
  notification channel.
- Fixed `file_paths.xml` so downloaded/installed APKs, generated projects and
  keystores are all inside the declared FileProvider roots.
- Reworked `generateWebViewProject()` so the generated "Website to APK" Gradle
  project actually compiles (valid Kotlin DSL settings, manifest and activity).
- Release signing now reads `keystore.properties` or the
  `KEYSTORE_PASSWORD`/`KEY_ALIAS`/`KEY_PASSWORD` environment variables;
  debug builds get a `.debug` application id suffix so both can coexist.
- Tightened ProGuard/R8 rules for the Gson/Retrofit models used by the GitHub,
  Drive and AI clients.
- Replaced the custom `gradlew` downloader with a wrapper script that uses the
  official wrapper JAR when present and otherwise installs Gradle 8.9 into the
  standard wrapper location.

**App features**

- Build Studio now has a **Build Workflow** card: it checks whether
  `.github/workflows/smfta-android-build.yml` exists in the selected repository
  and installs/repairs it with one tap (no manual YAML editing).
- GitHub source push now reuses unchanged blobs, so pushing a project is faster
  and hits fewer API limits.
- Abridged GitHub error messages now point to the workflow repair action.

## How to get the APK

### Direct download (ready now)

**https://github.com/saymonba71/Apps/releases/download/latest-build/SMFTA-Apps-Build-2.2.0-debug.apk**

1. Open the link on the Android phone.
2. Allow "install unknown apps" for the browser/file manager when Android asks.
3. Open the downloaded APK and install.

Every successful run of **Actions → Build Android APK → Run workflow** replaces
this `latest-build` release with the newest APK.

### From this repository

1. Open **Actions → Build Android APK → Run workflow**.
2. Download the `SMFTA-Apps-Build-debug-apk` artifact or the `latest-build` release.

Debug builds need no signing secrets.

### From inside the app

1. Import the project or connect a GitHub repository in **Import → GitHub**.
2. In **Build Studio**, tap **Check**, then **Install / Repair Workflow**.
3. Tap **Trigger Real Gradle Build** (start with `debug_apk`).
4. When the run succeeds, use **Verify & Download** to fetch, verify
   (SHA-256 + signature) and install the APK.

### Release APK / AAB

Add these repository secrets (*Settings → Secrets and variables → Actions*):

| Secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | `base64 -w0 release-keystore.jks` output |
| `KEYSTORE_PASSWORD` | Keystore store password |
| `KEY_ALIAS` | Key alias |
| `KEY_PASSWORD` | Key password |

Then run the workflow with `build_type` = `release_apk` or `release_aab`.

## Local build

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # unit tests
./gradlew bundleRelease        # Play Store AAB (needs signing config)
```

Requires JDK 17 and Android SDK 35. If you run `./gradlew` on a machine without
the official wrapper JAR, the script downloads Gradle 8.9 automatically.

## Verified builds

| Workflow | Build type | Result |
| --- | --- | --- |
| Build Android APK | debug APK (min? no) | ✅ success, `app-debug.apk` ~18.4 MB, signed with the Android debug key |
| SMFTA Android Build (`debug_apk`) | debug APK | ✅ success, artifact `smfta-debug_apk-N` |
| SMFTA Android Build (`release_apk` with a test keystore) | signed + R8 release | ✅ success, `app-release.apk` ~1.9 MB |
| SMFTA Android Build (`release_apk` without secrets) | release | ⛔ fails fast with a clear "add secrets" message (by design) |

APK metadata from CI: `package=com.smfta.appsbuild.debug`, `versionName=2.2.0-debug`,
`versionCode=6`, `minSdk=26`, `targetSdk=35`, SHA-256 printed in every run summary.

## Known limits

- APK/AAB files cannot be decompiled back into source projects; the importer
  and inspector are read-only tools for binaries.
- AAB package/version metadata needs `bundletool`; the app verifies the bundle
  structure and JAR signature instead.
- Release signing secrets must be added to GitHub manually — the app never
  uploads keystores or passwords.
