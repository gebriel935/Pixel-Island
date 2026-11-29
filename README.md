# Pixel Island

**Version:** 0.0.1 (Beta)  
**Status:** Public beta in development. Features and device compatibility may change.

Pixel Island is an Android app that displays an interactive, Dynamic Island-style overlay near the device's front camera. It is built with Kotlin and Jetpack Compose.

## Current functionality

- Interactive overlay powered by Android `WindowManager`.
- Optional accessibility overlay layer for devices where the normal application overlay cannot receive the required touch interactions.
- Media session information and playback controls for compatible media apps.
- Album artwork, playback progress and animated audio visualizer.
- Bluetooth audio connection status and battery information when the device exposes it.
- Notification previews through Android's Notification Listener permission.
- Battery and charging status.
- Countdown timer with pause, resume and quick time extension.
- Appearance settings, module toggles and a built-in feature test area.

## Device compatibility

The project is being generalized beyond Google Pixel devices.

- Minimum Android version configured in Gradle: Android 10 (API 29).
- Overlay positioning uses Android DisplayCutout geometry on Android 11 and newer when the system reports a top camera cutout.
- Devices that do not expose usable cutout geometry retain a centered position and manual X/Y adjustments.
- Manufacturer background restrictions and permission screens may differ between Samsung One UI, Xiaomi HyperOS, Motorola, OnePlus and other Android builds.

**Testing status:** Google Pixel 9a is the current development device. Other manufacturers and foldable devices must be tested before they can be advertised as verified compatible.

## Permissions

Depending on the modules enabled, Pixel Island may request:
- Display over other apps.
- Notification access.
- Bluetooth connection access.
- Notification permission for its foreground-service notification.
- Optional Accessibility service access for the alternate overlay layer.

The Accessibility service configuration does not request access to window content and does not request gesture control. Users should enable it only if they understand why the app needs the alternate overlay layer.

## Build with GitHub Actions

Pushes to the `main` branch start the workflow at `.github/workflows/android.yml`. A successful workflow uploads a debug APK named `Pixel-Island-APK` under **Actions → Artifacts**.

The current workflow produces a debug APK for testing. A public release still needs a separately configured release build, secure signing, privacy and store-policy review, and testing on representative devices.

## Project status

Pixel Island is under active development. Compatibility claims should be based on actual device testing, not only successful compilation.

## Promotion

See [PROMOTION.md](PROMOTION.md) for launch copy, a short demo-video outline and the public-release checklist.

## Help test Pixel Island

If you have an Android phone from another manufacturer, see [DEVICE_TESTING.md](DEVICE_TESTING.md) and report the exact device and Android version. Please report only tests performed on a real device.

Bug reports and feature ideas can be submitted through the GitHub issue templates.
