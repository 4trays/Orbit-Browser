# Orbit Browser

Orbit is a lightweight Android browser built with Kotlin and Jetpack Compose on top of the system WebView. Everything is controlled through a single floating **orb**: tap it to search, hold it for navigation, and slide it to flip through grouped tabs.

[![Build APK](https://github.com/4trays/Orbit-Browser/actions/workflows/build.yml/badge.svg)](https://github.com/4trays/Orbit-Browser/actions)

## Features

### Orb controls
- **Tap** to open the search bar with live suggestions and search history.
- **Hold** to open the navigation card: back, forward, reload, home, share, downloads, translate, ad blocker, tabs and settings.
- **Slide up or down** to move through the pages of the selected tab group, like short-video feeds.
- Customizable orb: 6 body styles, 5 loading animations, gallery image (JPG, PNG, GIF) and adjustable size.
- Live network speed and free storage on the navigation card.

### Tabs
- Tab switcher with thumbnails, tab groups and pinned tabs.
- Drag a tab onto another one to create a group.
- Copy URL, mute and pin for tabs and groups.
- Tabs and groups are restored when the app is reopened.
- Grouped tabs keep audio and video playing in the background.

### Browsing
- Desktop mode, pull-to-refresh and full-screen video.
- Built-in ad blocker with popup and redirect protection.
- Blocked sites list with subdomain matching.
- Inspect Element in desktop mode (Console, Elements, Network, Resources, Sources and more).
- Long-press images and videos to download, copy the URL or search with Google Lens.
- Search by image using the **+** button in the search bar.
- Page translation, history, browsing data cleanup and an optional cache-first mode.
- Selectable home page: DuckDuckGo, Google, Brave, Yahoo, Yandex or a custom URL.

### Downloads
- Own download manager with pause, resume and cancel.
- Progress, size and speed shown in the Downloads page and in the notification.
- Unencrypted HLS (`.m3u8`) video streams are supported.
- Built-in preview for images, video, audio, PDF and text files.
- Files are saved to the device **Download** folder.

### Personalization and security
- 16 color themes.
- App lock with PIN or pattern, including a 30 second cooldown after 4 wrong attempts.
- Interactive first-run tutorial.
- Update check against the latest GitHub release every time the app is opened.

## Screens at a glance

| Gesture | Action |
| --- | --- |
| Tap orb | Search |
| Hold orb | Navigation card |
| Slide orb | Previous or next page in the current tab group |
| Back (system) | Previous page, closes popups, press twice to exit |

## Project structure

```
app/src/main/java/com/4collective/orbit/
├── MainActivity.kt   Entry point, lock and update triggers
├── Screen.kt         Main screen, panels, sheets and navigation
├── Browser.kt        Tabs, WebView setup, ad blocker, history, settings state
├── Orb.kt            Orb gestures, styles and loading animations
├── Tabs.kt           Tab switcher, groups and drag and drop
├── Pages.kt          Downloads page and shared page components
├── Panels.kt         Settings, history, blocked sites and theme picker
├── Downloads.kt      Download service, notifications and HLS support
├── Preview.kt        Media, PDF and text preview
├── Lock.kt           App lock (PIN and pattern)
├── About.kt          About page and update checker
├── Notice.kt         In-app notifications
├── Tutorial.kt       Interactive tutorial
└── Theme.kt          Color palettes
```

The Kotlin package is `com.fourcollective.orbit`. The source folder is named `4collective` because a package segment cannot start with a digit.

## Requirements

- Android 8.0 (API 26) or newer
- Android System WebView, kept up to date

## Build

The project is built by GitHub Actions on every push. To build locally:

```
gradle assembleRelease
```

The APK is generated in `app/build/outputs/apk/release/`.

## Signing

Release builds are signed when the following repository secrets exist. Without them the build falls back to the debug key, so it still succeeds.

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | Base64 of the keystore file |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Key alias |
| `KEY_PASSWORD` | Key password |

Create the keystore and its Base64 text:

```
keytool -genkeypair -v -keystore orbit.jks -alias orbit -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 orbit.jks > ks.txt
```

Never commit the keystore. If it is lost, new versions can no longer be installed over existing ones. Keep a backup.

## Releasing

1. Open **Releases** and choose **Draft a new release**.
2. Create a new tag such as `v2.2`. It must be higher than the previous version.
3. Add a title and description. They are shown in the in-app update card.
4. Publish the release.

The workflow builds the APK, sets the app version from the tag name, and attaches `Orbit-<tag>.apk` to the release assets.

## Permissions

| Permission | Used for |
| --- | --- |
| Internet | Browsing, update check, suggestions |
| Notifications | Download progress and controls |
| Foreground service (data sync) | Downloads that continue in the background |
| Storage (Android 9 and below) | Saving downloads to the Download folder |

## Known limitations

- DRM protected, encrypted and live streams cannot be downloaded.
- The ad blocker works at the request level and cannot remove ads that are part of a video stream.
- Google may refuse sign-in inside WebView.
- DNS and VPN settings are system level and cannot be changed from the app.

## Developer

Developed by [4trays](https://github.com/4trays) · 4collective
