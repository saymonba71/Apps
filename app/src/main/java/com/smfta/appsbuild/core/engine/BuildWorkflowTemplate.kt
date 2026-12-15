package com.smfta.appsbuild.core.engine

/**
 * Embedded copy of `.github/workflows/smfta-android-build.yml`.
 *
 * The app installs this file into the selected repository root so GitHub can
 * dispatch the workflow that produces real Debug APK, Release APK and Release AAB
 * artifacts. Keep it in sync with the workflow file shipped in this repository.
 */
object BuildWorkflowTemplate {
    const val FILE_NAME = "smfta-android-build.yml"

    val content: String = """
name: SMFTA Android Build

on:
  workflow_dispatch:
    inputs:
      build_type:
        description: "Build type: debug_apk, release_apk or release_aab"
        required: false
        default: "debug_apk"
        type: choice
        options:
          - debug_apk
          - release_apk
          - release_aab
      app_name:
        description: "Application display name"
        required: false
        default: "SMFTA Apps Build"
        type: string
      package_name:
        description: "Android applicationId"
        required: false
        default: "com.smfta.appsbuild"
        type: string
      version_name:
        description: "versionName"
        required: false
        default: "2.2.0"
        type: string
      version_code:
        description: "versionCode (positive integer)"
        required: false
        default: "6"
        type: string

permissions:
  contents: read

concurrency:
  group: smfta-android-build-${'$'}{{ github.ref }}
  cancel-in-progress: false

env:
  GRADLE_OPTS: "-Dorg.gradle.daemon=false -Dorg.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8"

jobs:
  build:
    name: Build Android artifact
    runs-on: ubuntu-latest
    timeout-minutes: 60
    steps:
      - name: Checkout source
        uses: actions/checkout@v4

      - name: Setup JDK 17
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "17"

      - name: Setup Android SDK
        uses: android-actions/setup-android@v3
        with:
          packages: "platforms;android-35 build-tools;35.0.0 platform-tools"

      - name: Setup Gradle
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.9"
          cache-read-only: false

      - name: Locate Android project
        id: project
        shell: bash
        run: |
          set -euo pipefail
          if [ -f "settings.gradle.kts" ] || [ -f "settings.gradle" ]; then
            ROOT="${'$'}PWD"
          elif [ -f "android/settings.gradle.kts" ] || [ -f "android/settings.gradle" ]; then
            ROOT="${'$'}PWD/android"
          else
            echo "::error::No Gradle project found. Push the project source first."
            exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"

      - name: Resolve build inputs
        id: inputs
        shell: bash
        env:
          IN_TYPE: ${'$'}{{ inputs.build_type }}
          IN_NAME: ${'$'}{{ inputs.app_name }}
          IN_PKG: ${'$'}{{ inputs.package_name }}
          IN_VER: ${'$'}{{ inputs.version_name }}
          IN_CODE: ${'$'}{{ inputs.version_code }}
        run: |
          set -euo pipefail
          BUILD_TYPE="${'$'}{IN_TYPE:-debug_apk}"
          PACKAGE="${'$'}{IN_PKG:-com.smfta.appsbuild}"
          VERSION_CODE="${'$'}{IN_CODE:-6}"
          if ! [[ "${'$'}PACKAGE" =~ ^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+${'$'} ]]; then
            echo "::error::Invalid package name"
            exit 1
          fi
          if ! [[ "${'$'}VERSION_CODE" =~ ^[1-9][0-9]*${'$'} ]]; then
            echo "::error::version_code must be a positive integer"
            exit 1
          fi
          {
            echo "build_type=${'$'}BUILD_TYPE" >> "${'$'}GITHUB_OUTPUT"
            echo "app_name=${'$'}{IN_NAME:-SMFTA Apps Build}" >> "${'$'}GITHUB_OUTPUT"
            echo "package_name=${'$'}PACKAGE" >> "${'$'}GITHUB_OUTPUT"
            echo "version_name=${'$'}{IN_VER:-2.2.0}" >> "${'$'}GITHUB_OUTPUT"
            echo "version_code=${'$'}VERSION_CODE" >> "${'$'}GITHUB_OUTPUT"
          }

      - name: Configure Gradle properties
        shell: bash
        working-directory: ${'$'}{{ steps.project.outputs.root }}
        env:
          PACKAGE_NAME: ${'$'}{{ steps.inputs.outputs.package_name }}
          APP_NAME: ${'$'}{{ steps.inputs.outputs.app_name }}
          VERSION_NAME: ${'$'}{{ steps.inputs.outputs.version_name }}
          VERSION_CODE: ${'$'}{{ steps.inputs.outputs.version_code }}
        run: |
          set -euo pipefail
          touch gradle.properties
          grep -q '^android.useAndroidX=' gradle.properties || echo 'android.useAndroidX=true' >> gradle.properties
          grep -q '^kotlin.code.style=' gradle.properties || echo 'kotlin.code.style=official' >> gradle.properties
          grep -vE '^(packageName|appName|versionName|versionCode)=' gradle.properties > gradle.properties.tmp || true
          mv gradle.properties.tmp gradle.properties
          {
            echo ""
            echo "# Injected by the SMFTA Android Build workflow"
            echo "packageName=${'$'}PACKAGE_NAME"
            echo "appName=${'$'}APP_NAME"
            echo "versionName=${'$'}VERSION_NAME"
            echo "versionCode=${'$'}VERSION_CODE"
          } >> gradle.properties
          [ -f gradlew ] && chmod +x gradlew || true

      - name: Decode release keystore
        if: ${'$'}{{ inputs.build_type != 'debug_apk' }}
        shell: bash
        working-directory: ${'$'}{{ steps.project.outputs.root }}
        env:
          KEYSTORE_B64: ${'$'}{{ secrets.ANDROID_KEYSTORE_BASE64 }}
          KEYSTORE_PASSWORD: ${'$'}{{ secrets.KEYSTORE_PASSWORD }}
          KEY_ALIAS: ${'$'}{{ secrets.KEY_ALIAS }}
          KEY_PASSWORD: ${'$'}{{ secrets.KEY_PASSWORD }}
        run: |
          set -euo pipefail
          if [ -z "${'$'}{KEYSTORE_B64:-}" ] || [ -z "${'$'}{KEYSTORE_PASSWORD:-}" ] || [ -z "${'$'}{KEY_ALIAS:-}" ] || [ -z "${'$'}{KEY_PASSWORD:-}" ]; then
            echo "::error::Release builds need ANDROID_KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD repository secrets."
            exit 1
          fi
          umask 077
          printf '%s' "${'$'}KEYSTORE_B64" | base64 --decode > release-keystore.jks
          chmod 600 release-keystore.jks
          if [ -d app ]; then
            cp release-keystore.jks app/release-keystore.jks
            chmod 600 app/release-keystore.jks
          fi

      - name: Build debug APK
        if: ${'$'}{{ inputs.build_type == 'debug_apk' }}
        shell: bash
        working-directory: ${'$'}{{ steps.project.outputs.root }}
        run: gradle --no-daemon --build-cache --parallel --stacktrace --console=plain assembleDebug

      - name: Build release APK
        if: ${'$'}{{ inputs.build_type == 'release_apk' }}
        shell: bash
        working-directory: ${'$'}{{ steps.project.outputs.root }}
        env:
          KEYSTORE_PASSWORD: ${'$'}{{ secrets.KEYSTORE_PASSWORD }}
          KEY_ALIAS: ${'$'}{{ secrets.KEY_ALIAS }}
          KEY_PASSWORD: ${'$'}{{ secrets.KEY_PASSWORD }}
        run: gradle --no-daemon --build-cache --parallel --stacktrace --console=plain assembleRelease

      - name: Build release AAB
        if: ${'$'}{{ inputs.build_type == 'release_aab' }}
        shell: bash
        working-directory: ${'$'}{{ steps.project.outputs.root }}
        env:
          KEYSTORE_PASSWORD: ${'$'}{{ secrets.KEYSTORE_PASSWORD }}
          KEY_ALIAS: ${'$'}{{ secrets.KEY_ALIAS }}
          KEY_PASSWORD: ${'$'}{{ secrets.KEY_PASSWORD }}
        run: gradle --no-daemon --build-cache --parallel --stacktrace --console=plain bundleRelease

      - name: Collect artifacts
        id: collect
        shell: bash
        working-directory: ${'$'}{{ steps.project.outputs.root }}
        env:
          BUILD_TYPE: ${'$'}{{ steps.inputs.outputs.build_type }}
        run: |
          set -euo pipefail
          OUT="${'$'}RUNNER_TEMP/smfta-artifacts"
          rm -rf "${'$'}OUT" && mkdir -p "${'$'}OUT"
          case "${'$'}BUILD_TYPE" in
            debug_apk)   PATTERN="app/build/outputs/apk/debug/*.apk" ;;
            release_apk) PATTERN="app/build/outputs/apk/release/*.apk" ;;
            release_aab) PATTERN="app/build/outputs/bundle/release/*.aab" ;;
          esac
          shopt -s nullglob
          found=0
          for f in ${'$'}PATTERN; do
            cp "${'$'}f" "${'$'}OUT"/
            found=$((found + 1))
            sha256sum "${'$'}f" | tee -a "${'$'}GITHUB_STEP_SUMMARY"
          done
          if [ "${'$'}found" -eq 0 ]; then
            case "${'$'}BUILD_TYPE" in
              release_aab) EXT="aab" ;;
              *)           EXT="apk" ;;
            esac
            while IFS= read -r f; do
              cp "${'$'}f" "${'$'}OUT"/
              found=$((found + 1))
              sha256sum "${'$'}f" | tee -a "${'$'}GITHUB_STEP_SUMMARY"
            done < <(find . -type f -name "*.${'$'}{EXT}" -not -path "./.git/*" -not -path "*androidTest*" | head -20)
          fi
          if [ "${'$'}found" -eq 0 ]; then
            echo "::error::Gradle produced no artifact matching ${'$'}PATTERN"
            exit 1
          fi
          echo "artifact_dir=${'$'}OUT" >> "${'$'}GITHUB_OUTPUT"

      - name: Upload build artifact
        uses: actions/upload-artifact@v4
        with:
          name: smfta-${'$'}{{ steps.inputs.outputs.build_type }}-${'$'}{{ github.run_number }}
          path: ${'$'}{{ steps.collect.outputs.artifact_dir }}/*
          if-no-files-found: error
          retention-days: 14

      - name: Clean signing material
        if: ${'$'}{{ always() }}
        shell: bash
        working-directory: ${'$'}{{ steps.project.outputs.root }}
        run: |
          rm -f release-keystore.jks app/release-keystore.jks || true
""".trimIndent()
}
