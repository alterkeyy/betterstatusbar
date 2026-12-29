# BetterStatusBar

**English** | [简体中文](./README.zh.md) | [Roadmap](./ROADMAP.md)

An LSPosed module, originally forked from [StatusBarBrightnessGesture](https://github.com/mbatthew/StatusBarBrightnessGesture). It lets you swipe horizontally on the status bar to control screen brightness — works with the notification shade open or closed, and on the lockscreen.

## Version 2.2.1

Pulling down keeps control of the notification shade even if you then move sideways. Cancelling a swipe clears the temporary brightness without committing it. Home now shows when settings need to be synced for the next System UI restart. After granting the permission below, tap **Sync settings** to retry. Custom intents accept both relative and fully qualified activity names.

## Version 2.2.0

The app now uses [oneui-design](https://github.com/tribalfs/oneui-design) and SESL 8 with a custom One UI 9-style floating tab bar. Switch between Settings, Home and Logs without losing your scroll position. The home page reports whether the module is active in the app process. The settings page groups tap actions by battery icon, clock and empty space.

This version requires **LibXposed API 102 or later**. Keep System UI in scope for gestures and the module app in scope for its activation status. Reboot after updating. Hot reload is disabled.

## New in v2.0.0 (LibXposed)

- **Migrated to LibXposed (API 101)**: Improved performance and better compatibility with modern LSPosed versions.
- **Customizable Tap Actions**: Assign single tap, double tap, or long press actions to the battery icon, clock, or empty status bar areas.
- **System Toggles**: Toggle Dark Mode, Power Saving, or Lock Screen directly from the status bar.
- **Haptic Feedback**: Subtle vibration feedback when adjusting brightness or triggering actions.
- **Relative Brightness**: Option to adjust brightness relative to current levels instead of absolute positioning.
- **Swipe sensitivity** adjusts brightness gain in relative mode.
- **Gesture Logging**: Built-in log viewer to debug gesture detection and preference updates.

## Requirements

- **Android 13** or higher (SDK 33+)
- [Magisk](https://github.com/topjohnwu/Magisk) (rooted device)
- LSPosed or another framework providing **LibXposed API 102 or higher**

## Installation

1. Install the APK from [GitHub Releases](https://github.com/alterkeyy/betterstatusbar/releases/latest) or the [LSPosed repository](https://modules.lsposed.org/module/dev.module.betterstatusbar/)
2. Open LSPosed → Modules → enable **betterstatusbar**
3. Ensure the scope includes **System UI**
4. Reboot
5. Open the app and configure your preferences

### One-time ADB setup (required for toggle persistence across reboots)

Connect your device via ADB and run:
```bash
adb shell pm grant dev.module.betterstatusbar android.permission.WRITE_SECURE_SETTINGS
```
After granting access, open Home and tap **Sync settings**. The app writes existing preferences and checks each saved value. The permission normally survives reboots and app updates.

## Usage

- **Swipe Right/Left**: Increase or decrease brightness by sliding horizontally across the status bar.
- **Tap Actions**: 
  - **Battery Icon**: Single tap to see battery usage, or customize for other actions.
  - **Clock**: Single tap to see alarms, or customize for other actions.
  - **Empty Area**: Double tap to sleep/lock screen (if configured), etc.
- **Works Everywhere**: Lockscreen, notification shade open, or while using apps.
- **Indicator**: A non-intrusive percentage overlay follows your swipe, styled with your wallpaper's accent colour.

## Settings

Open the app to configure:
- **Gestures**: Enable/disable brightness swipe and tap actions.
- **Brightness Mode**: Choose between absolute (position-based) or relative (increment-based) adjustment.
- **Haptics**: Adjust the intensity of vibration feedback (None to Strong).
- **Sensitivity** controls the brightness change for a given swipe in relative mode.
- **Custom Actions**: Map Single Tap, Double Tap, and Long Press for:
  - Battery Icon
  - Time/Clock
  - Status Bar Background
- **Action Types**:
  - Launch Intent (System Alarms, Power Usage, etc.)
  - Toggle Dark Mode
  - Toggle Power Saving
  - Lock Screen
  - to be added ...

## Compatibility

Works on most AOSP-based Android 13+ ROMs including:
- Pixel stock (GrapheneOS, CalyxOS)
- LineageOS and derivatives (crDroid, EvolutionX, DerpFest, etc.)

**Note**: May not work on heavily customized ROMs as they often replace standard SystemUI status bar classes.

## Previously tested on (before API 102 migration)

- Samsung tab S8, OneUI 8 Android 16, latest LSPosed v2.0.3

The API 102 migration still requires device validation with an API 102-compatible framework.

## Build checks and releases

Use JDK 21, Android SDK Platform 37.1 and Build Tools 37.0.0. The app targets Android 16 and runs on Android 13 or later. For GitHub Packages, set `gpr.user` and `gpr.key` in the ignored `local.properties` file or export `GITHUB_ACTOR` and `GITHUB_PACKAGES_TOKEN` with package read access. Do not commit credentials.

```sh
python3 app/src/test/python/test_maintenance_contract.py
./gradlew test lint :app:assembleDebug :app:assembleRelease
```

Releases use semantic versions in `MAJOR.MINOR.PATCH` form. Increase MAJOR for incompatible changes, MINOR for compatible features, and PATCH for compatible fixes. Update `appVersionName` in `gradle.properties` to the next version before creating its matching `vMAJOR.MINOR.PATCH` tag. Android `versionCode` remains an internal, monotonically increasing commit count; it is not part of the public version name.

Every branch push and pull request to `main` runs debug and release unit tests, lint, and a debug build. Branch builds upload a SHA-named APK artifact. Each push to `main` also publishes a signed prerelease such as `2.1.122-main.42.1+abcdef0`; it does not become the latest stable release. A matching SemVer tag on a commit already in `main`, such as `v2.1.122`, publishes the stable Release APK and its SHA-256 checksum. Both release paths reject a missing or incompatible signing key and validate the package, version, and APK signature against existing version 2.1.121 installs.

The repository Actions secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` contain the compatible signing key. Keep keystore files and passwords out of Git.

Before publishing a new build, check navigation, rotation, settings persistence and log updates. Testing the actual brightness gestures requires System UI running with the module enabled on an API 102-compatible framework.

## Contributing

Feel free to submit Pull Requests or open Issues to discuss new features and bug fixes! 

## Acknowledgments

The creation of this project was made possible by the following outstanding open-source projects.
[mbatthew/StatusBarBrightnessGesture](https://github.com/mbatthew/StatusBarBrightnessGesture)
## License

This project is licensed under the MIT License - see the [LICENSE](./LICENSE) file for details.
