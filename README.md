# Thor Script Manager

[![Android CI](https://github.com/BrianJr03/thor-script-manager/actions/workflows/android-ci.yml/badge.svg)](https://github.com/BrianJr03/thor-script-manager/actions/workflows/android-ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

An installer and manager for [AynRamScript](https://github.com/asa07-salihg/AynRamScript) on AYN Thor dual-screen
handhelds. Install any release from GitHub, keep several versions side by side, start and stop them, see which one is
running, and chart what the script does with memory. Built for the gamepad first, on both screens; touch works too.

Thor Script Manager (ThorSM for short) never changes the script itself (`dropcache_body.sh`, `dropcache_ctl.sh`,
`dropcache_tuning.sh`). The only edit is the path inside the small launcher files, so each version folder runs its own
copy.

| Top screen | Bottom screen |
|---|---|
| ![Active](docs/screenshots/active.png) | ![Control panel](docs/screenshots/panel.png) |
| ![Code](docs/screenshots/code.png) | ![What this line does](docs/screenshots/code-explanation.png) |
| ![Performance](docs/screenshots/performance.png) | ![Watched apps](docs/screenshots/apps.png) |
| ![Versions](docs/screenshots/versions.png) | ![Uninstall](docs/screenshots/uninstall.png) |

![Code in full screen](docs/screenshots/code-fullscreen.png)

## Install

1. Download `thor-script-manager-<version>.apk` from [Releases](https://github.com/BrianJr03/thor-script-manager/releases)
   and install it on the handheld.
2. Open it. On first run it asks for **all files access**, which it needs to install into `Download/AynRamScript`. On
   the Thor, **Grant with root** turns it on directly; otherwise **Open settings** takes you to the switch.
3. Go to **Browse**, open AynRamScript, pick a release and a package (Auto, 16 GB, 12 GB or 8 GB; the dialog shows
   which one matches your RAM), and install it.
4. Press **Start plus** (Y on the version, or the big button on the bottom screen).

Start plus is the mode AynRamScript recommends: cache control (drop the file cache when free memory runs low while a
watched app is open) plus switching on the RAM the Thor's power saving parks, in the zone the GPU can use, and giving
it back when the app closes. Start is cache control only.

Requires Android 13 or newer. Made for the AYN Thor; other handhelds work through the firmware's Run script as Root
menu (see [Root shell](#root-shell-and-the-pserverbinder-fallback)).

## Screens

**Top screen** (display 0): a rail with seven sections (A to Z, then Uninstall last) and a content pane.

| Section | What it does |
|---|---|
| Active | The watched apps (Choose apps), controls for the installed version (Start plus, Start, Stop, Autostart on/off), then the active version, the one that ran last, running state, process, mode (plus/basic) and autostart. Live memory strip. |
| Browse | Every script ThorSM supports (AynRamScript, SaveScript): what it does, its repo, the latest release, what's installed, whether an update is out and whether it runs. A opens its page: installed version folders and the GitHub releases with date and notes. Install a release and package, start a version, delete a folder, or Make active. Opening a page doesn't switch scripts. |
| Code | Any installed version's scripts, a line at a time (the launcher, `dropcache_ctl.sh`, `dropcache_body.sh`, `dropcache_tuning.sh`, `dropcache.conf.example`). The bottom screen explains the line you're on: what it does, what it touches in the system, and what the function around it is for. L2/R2 jump 20 lines. |
| Performance | The active script's log split into sessions. Charts over time for free memory, file cache, `psi_full10` and free outside Movable, with markers for drops (rule and MB freed), plus passes and blocks given back. A per-session summary and the watched-app sessions. |
| Settings | Package to install by default, live memory refresh rate, second display on/off, new script release notifications, root and storage status, install folder. |
| Tools | The watched-apps picker (runs `apps`, edits `APPS=` in `dropcache.conf`, offers a restart) and Report (runs `report`, shows `dropcache_report.txt`, Share). |
| Uninstall | What uninstalling does, and the button for it (runs `uninstall` after a confirmation). Version folders stay. |

**Bottom screen** (the first non-zero display): a compact control panel with the running state, version and package,
mode, a live free/file cache sparkline, and big Start plus / Start / Stop / Report buttons. It runs in its own task
(`PanelActivity`) and shares state with the top screen through one Hilt singleton (`ScriptRepository`), so both
screens always agree. On a single-screen device the panel sits on the right of the top screen instead. With Second
display off in Settings, ThorSM leaves the bottom screen alone; Code shows its explanations under the code.

## Gamepad

| Button | Action |
|---|---|
| D-pad | Move. Up and Down on the rail open each section as you go. Right from the rail enters the content, Left at its edge returns to the rail (and brings the rail back in full screen). |
| A | Select / activate |
| B / Back | Back, from the inside out: closes a dialog, viewer or a script's page in Browse, leaves full screen, returns from the content to the rail, then from any section's rail to Active. On Active's rail it leaves the app. |
| L1 / R1 | Previous / next section |
| L2 / R2 | In Code: up / down 20 lines |
| Y | Full screen in any section: the rail slides away. |
| X | On an installed version: Delete. On a script in Browse: check it again. |
| Start | In the watched-apps picker: scroll back up to Save |

Every control has a visible focus ring. The report viewer scrolls with the D-pad.

## Folder layout

```
/sdcard/Download/AynRamScript/
├── 8.3-16gb/                  one folder per <tag>-<package>
│   ├── dropcache_ctl.sh        unchanged
│   ├── dropcache_body.sh       unchanged
│   ├── dropcache_tuning.sh     unchanged
│   ├── dropcache_run_plus.sh   launcher, path rewritten to this folder
│   ├── dropcache_run_basic.sh  " (dropcache_run.sh before 8.6)
│   ├── dropcache_stop.sh       "
│   ├── ...                     the other launchers
│   ├── dropcache.conf          your settings (created by the apps picker, copied on upgrade)
│   ├── dropcache_status.txt    written by the script on every command
│   └── dropcache_report.txt    written by Report
└── 8.4-auto/
```

Install steps: download `AynRamScript-<package>.zip` from the release (8.0 names it `AynRamScript-8.0-<package>.zip`;
both are recognized), unpack the `AYNRAMSCRIPT/` contents in the app's private cache, rewrite what `sh` runs in each launcher (the
`/sdcard/.../dropcache_ctl.sh` path, or from 8.6 the `"$(find ... -name dropcache_ctl.sh ...)"` lookup) to
`'/sdcard/Download/AynRamScript/<tag>-<package>/dropcache_ctl.sh'` and strip CRLF, then copy the files into the version folder. A reinstall keeps `dropcache.conf` and the status, report and
app list files. After installing, ThorSM offers to copy `dropcache.conf` from the active (or last run) version.

The watched-apps picker (Tools) lists installed apps by name, with the ones already watched first. Watched apps that
are no longer installed are left out and dropped from `APPS=` at the next save.

The active version can't be deleted. Start another version or uninstall first.

**Manual install.** Shared storage is case-insensitive, so an existing manual install at `Download/AYNRAMSCRIPT` is the
same folder as `Download/AynRamScript`. ThorSM then uses the folder under its name on disk (for example
`/sdcard/Download/AYNRAMSCRIPT/8.4-16gb/`), shows the manual install as "Manual install", can start and stop it, but
never deletes it; the version folders are subfolders next to its files.

Nothing is renamed on shared storage: the Thor's MediaProvider refuses directory renames from apps.

The running copy lives where the script puts it: `/data/local/tmp/dropcache_body.sh`, `dropcache_tuning.sh`,
`dropcache.conf`, `dropcache_log.txt`, `dropcache.mode`, the lock in `dropcache.lock/pid`, and the autostart line in
`/data/boot_start.sh`. Only one copy runs at a time, system-wide, so starting a different version stops the running
one first; ThorSM asks before doing that.

## Active and last ran

- **Active**: with root, the version whose `dropcache_body.sh` and `dropcache_tuning.sh` match the copy in
  `/data/local/tmp` (MD5), else `VERSION=` and `TUNING=` from those files. Without root, the version started most
  recently.
- **Last ran**: the newest start, from line 2 of each folder's `dropcache_status.txt` (`running (pid N), plus`) and the
  app's own run history (DataStore).
- **Running**: the pid in `/data/local/tmp/dropcache.lock/pid` is alive and its `/proc/<pid>/cmdline` contains
  `dropcache_body`. Without root this shows as unknown.
- **Mode**: `/data/local/tmp/dropcache.mode`, else the status line, else the last start in the history.
- **Autostart**: whether `/data/boot_start.sh` contains `dropcache_body`.

## Permissions

| Permission | Why |
|---|---|
| `MANAGE_EXTERNAL_STORAGE` (all files access) | Install into `Download/AynRamScript` (where Run script as Root can pick the files) and read the status and report files there. Requested on first run. With the root shell, "Grant with root" sets the appop in both package and uid mode, like the Settings toggle (MediaProvider checks the package mode). |
| `INTERNET` | The GitHub releases API (public, no auth, 60 requests an hour) and the release zips. |
| `POST_NOTIFICATIONS` | Only when New script releases is turned on in Settings: a notification when a new AynRamScript release is out. ThorSM checks GitHub every 6 hours in the background (WorkManager, only with a network), and tapping the notification opens that script's page in Browse. |

## Root shell and the PServerBinder fallback

On the AYN Thor, ThorSM runs commands through the firmware's `PServerBinder` service (ported from Command Panel's
`VendorRootShell`): service `PServerBinder`, transaction `0`, request `[command, waitFlag]`, reply as UTF-8 bytes. A
command is `sh '<version folder>/dropcache_ctl.sh' start plus|start|stop|report|apps|autostart on|off|uninstall`.

From 8.5, `start` opens AynRamScript's own window (`dropcache_picker.dex`, watched apps and autostart) and waits up to
200 seconds for an answer; no argument or `dropcache.conf` setting skips it. When the version folder has that file,
ThorSM runs Start in the background (`... start plus > /dev/null 2>&1 &`), asks the user to answer the window, and
watches `dropcache_status.txt` for the result, the same way as the fallback below.

PServerBinder limits, measured on a Thor (firmware 1.0.0.377): it returns only the first line of stdout, cut at 64 KiB,
and a command of much more than 256 characters returns nothing. ThorSM keeps each command short, runs longer ones
from a script in its private files, joins multi-line output into one line (`tr '\n' '\036'`), and reads the log in
60 KB chunks.

Handhelds without `PServerBinder` (Retroid, for example) fall back to the firmware menu. ThorSM shows the exact file to
pick, for example:

```
Settings > Handheld Settings > Run script as Root
/sdcard/Download/AynRamScript/8.4-auto/dropcache_run_plus.sh
```

(The menu is called Odin Settings or Thor Settings on some firmware, and sits under Advanced on Retroid.) ThorSM then
watches that folder's `dropcache_status.txt` every 2 seconds, for up to 10 minutes, and updates both screens and the
run history as soon as the script writes to it. Without root, Performance reads the last 25 log lines from the status
file instead of the full log.

## Build

Same stack as Command Panel: Kotlin 2.3.10, AGP 9.0.1, Jetpack Compose + Material 3, Hilt + KSP, coroutines,
navigation-compose, DataStore. compileSdk/targetSdk 37, minSdk 33, JVM 17.

```sh
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk, id jr.brian.thorsm.debug
./gradlew testDebugUnitTest
```

The debug build installs next to a release build (`.debug` suffix, "ThorSM Debug").

## App updates

The release build checks [ThorSM's latest release](https://github.com/BrianJr03/thor-script-manager/releases/latest)
on launch, at most every 6 hours, and offers a newer version with its notes. **Update** downloads the APK and, with the
Thor's root shell, installs it in place (`pm install -r`) and opens the app again. Without the root shell it hands the
APK to Android's installer, which asks once for permission to install apps. Settings, App updates, checks any time.
Debug builds don't update themselves (they have another package name).

## Releases and signing

CI mirrors Command Panel:

- **Android CI** (`.github/workflows/android-ci.yml`): on every push and pull request to `main`, runs the unit tests
  and uploads a debug APK.
- **Build Release** (`.github/workflows/build-release.yml`): builds a signed release APK.
  - Push to `main` that changes `versionName` in `app/build.gradle.kts`: an early-access APK as a workflow artifact
    (90 days). Add `[skip-version-check]` to the commit message to force one.
  - Run it by hand (Actions, Build Release, Run workflow) with a tag such as `v1.0.0` to create a GitHub release with
    the APK, using `RELEASE_NOTES.md` as the release text.

Signing uses four repository secrets: `KEYSTORE_BASE64` (the `.jks`, base64), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and
`KEY_PASSWORD`. The keystore itself is never in the repo. For a local signed build, copy
`keystore.properties.example` to `keystore.properties` (git-ignored) and point it at the keystore:

```sh
./gradlew assembleRelease        # app/build/outputs/apk/release/app-release.apk, id jr.brian.thorsm
```

To release: bump `versionName` and `versionCode`, move the `[Unreleased]` entries in `CHANGELOG.md` under the new
version, write `RELEASE_NOTES.md`, push, then run Build Release with the new tag.

## Code map

| Path | What |
|---|---|
| `data/log/DropcacheLogParser.kt` | Pure Kotlin parser: log lines to events and sessions. Tested against the real logs from AynRamScript's `research/data` (`app/src/test/resources/logs`). |
| `data/install/` | Version folders, the installer and the launcher rewrite (tested with the real 8.3 zip). |
| `data/script/` | Script file names, commands, status file and root probe parsers. |
| `data/root/` | `VendorRootShell` (PServerBinder) and a suspending wrapper. |
| `domain/ActiveResolver.kt` | Decides active and last ran. |
| `data/ScriptRepository.kt` | The shared state both screens show; polls while visible, runs commands, watches the status file. |
| `ui/focus/GamepadFocus.kt` | `focusControl`, `FocusedBounds`, `paneDpadNavigation` ported from Command Panel. |
| `data/code/ShellExplainer.kt` | Explains script lines for any version: shell patterns, what a line touches in the system, and a curated description of each AynRamScript function and setting, falling back to the author's own comment above a function. Tested against the real 8.3 scripts. |
| `ui/top`, `ui/panel` | Top screen (rail + sections) and the bottom control panel. |

## Credits and license

- [AynRamScript](https://github.com/asa07-salihg/AynRamScript) by asa07-salihg (MIT) is the script this app manages.
  The unit tests use its real logs from `research/data` and its 8.3 `auto` release zip
  (`app/src/test/resources`), redistributed under its MIT license.
- The PServerBinder root shell, display topology and gamepad focus helpers are ported from
  [Command Panel](https://github.com/BrianJr03/command-panel).

Thor Script Manager is licensed under the [GNU General Public License v3.0](LICENSE).
