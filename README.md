# Explorer

A file manager for Android 11+. Fully offline: the app has no Internet permission.

Available in English and Spanish. It follows the phone's language, or you can pick one from the app (🌐 on the Home screen) or from *Settings › Apps › Explorer › Language* (Android 13+).

## Build

**Requirements:** [Android Studio](https://developer.android.com/studio) (it bundles the JDK and the Android SDK).

### With Android Studio

1. *File › Open* and select the project folder.
2. *Build › Generate App Bundles or APKs › Generate APKs*.

### From the command line

Tell Gradle where the Android SDK is, either with the `ANDROID_HOME` environment variable or with a `local.properties` file in the project root:

```properties
sdk.dir=C\:/Users/YOUR_USER/AppData/Local/Android/Sdk
```

If Java is not installed, use the one bundled with Android Studio:

```powershell
# Windows (PowerShell)
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
```

Build:

```bash
./gradlew assembleRelease      # Linux / macOS
gradlew.bat assembleRelease    # Windows
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`, and the first build of each
version is also saved as `dist/Explorer-v<version>.apk` (git-ignored). `dist/SHA256SUMS.txt` lists the
SHA-256 of every APK there. A file already in `dist/` is never replaced, so it always matches the
published release: raise `versionName` in `app/build.gradle.kts` for a new one.

### Signing

Without extra setup, the release APK is signed with your local debug key (fine for your own phone).
To sign with your own key, create `keystore.properties` in the project root (it is git-ignored):

```properties
storeFile=C:/path/to/your-key.jks
storePassword=...
keyAlias=...
keyPassword=...
```

## Install

Copy the APK to the phone and open it (Android will ask you to allow installs from that source).
On first launch, grant **All files access**.

## Privacy check

The build fails if any network permission or any networking, analytics or advertising library shows up
(`verifyReleaseOffline` task in `app/build.gradle.kts`).
