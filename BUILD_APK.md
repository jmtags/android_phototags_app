# Build a Test APK

This project is ready to build as a standard Android debug APK, but the local
machine needs Android Studio or the Android command-line SDK plus a JDK.

## Option 1: Android Studio

1. Install Android Studio.
2. Open `C:\codes\Android_PHOTOTAGS`.
3. Let Gradle sync finish.
4. Select `Build > Build Bundle(s) / APK(s) > Build APK(s)`.
5. Use the generated APK:

```text
C:\codes\Android_PHOTOTAGS\app\build\outputs\apk\debug\app-debug.apk
```

Transfer that APK to your Android phone and install it.

## Option 2: Command Line

This machine now has:

```text
Android Studio: C:\Program Files\Android\Android Studio
Android SDK: C:\Users\user\AppData\Local\Android\Sdk
Gradle: C:\tools\gradle-8.9
JDK: C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot
```

Build with:

```powershell
cd C:\codes\Android_PHOTOTAGS
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot'
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
& 'C:\tools\gradle-8.9\bin\gradle.bat' :app:assembleDebug --no-daemon --console=plain
```

The APK will be created at:

```text
C:\codes\Android_PHOTOTAGS\app\build\outputs\apk\debug\app-debug.apk
```

## Phone setup

1. Enable `Install unknown apps` for the app you use to open the APK.
2. Install the APK and open PhotoTags.
3. Configure the booth mode, camera, and supported printer in Admin. See
   [quick setup](docs/quick-setup.md) and the [user manual](docs/user-manual/PhotoTags_User_Manual_0.2.109_Expanded.pdf).
4. Verify capture, preview, and printing on the physical device and printer.

For an update, use the same application ID and signing certificate as the installed
app, with a version code at least as high as the installed version. Preserve the
signing key securely outside the repository.
