# Suresh DA Music

A basic Android player for audio files indexed on the device. It includes a browsable song list, play/pause, previous/next, and seeking.

## Build

Open this directory in Android Studio with Android SDK 35 installed, or use JDK 17+, Gradle 8.9, and the Android SDK:

```sh
gradle assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The app requests access to the device's audio library when first opened.

GitHub Actions builds this APK on every push and pull request. Download `app-debug` from the workflow run's artifacts.
