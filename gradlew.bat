@rem Gradle wrapper bootstrap for SMFTA Apps Build (Windows).
@echo off
setlocal EnableExtensions

set "APP_HOME=%~dp0"
set "GRADLE_VERSION=8.9"
set "DIST_URL=https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip"
set "WRAPPER_JAR=%APP_HOME%gradle\wrapper\gradle-wrapper.jar"

if exist "%WRAPPER_JAR%" (
  where java >nul 2>nul && (
    java -Xmx64m -Xms64m -Dorg.gradle.appname=gradlew -classpath "%WRAPPER_JAR%" org.gradle.wrapper.GradleWrapperMain %*
    exit /b %ERRORLEVEL%
  )
)

where gradle >nul 2>nul
if not errorlevel 1 (
  gradle %*
  exit /b %ERRORLEVEL%
)

set "GRADLE_HOME_DIR=%USERPROFILE%\.gradle\wrapper\dists\gradle-%GRADLE_VERSION%"
set "GRADLE_BIN=%GRADLE_HOME_DIR%\gradle-%GRADLE_VERSION%\bin\gradle.bat"
if not exist "%GRADLE_BIN%" (
  set "TMP_DIR=%TEMP%\smfta-gradle-%RANDOM%%RANDOM%"
  mkdir "%TMP_DIR%" >nul 2>nul
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ProgressPreference='SilentlyContinue'; Invoke-WebRequest -Uri '%DIST_URL%' -OutFile '%TMP_DIR%\gradle.zip'; Expand-Archive -LiteralPath '%TMP_DIR%\gradle.zip' -DestinationPath '%TMP_DIR%' -Force"
  if errorlevel 1 (
    echo Could not download Gradle %GRADLE_VERSION%. Install Gradle manually or check your internet connection.
    exit /b 1
  )
  if exist "%GRADLE_HOME_DIR%" rd /s /q "%GRADLE_HOME_DIR%"
  mkdir "%GRADLE_HOME_DIR%" >nul 2>nul
  move "%TMP_DIR%\gradle-%GRADLE_VERSION%" "%GRADLE_HOME_DIR%" >nul
)
call "%GRADLE_BIN%" %*
exit /b %ERRORLEVEL%
