# Thor Script Manager

[![Android CI](https://github.com/BrianJr03/thor-script-manager/actions/workflows/android-ci.yml/badge.svg)](https://github.com/BrianJr03/thor-script-manager/actions/workflows/android-ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

A manager for root shell scripts on AYN Thor dual-screen handhelds. It comes with two: AynRamScript, which manages
memory while you play, and SaveScript, which backs up your emulator saves. For each script you can install any release
from GitHub, keep several versions side by side, start and stop them, see which one is running, and read what the
code does. Built for the gamepad first, on both screens; touch works too.

Thor Script Manager (ThorSM for short) never changes a script itself. The only edit is the path inside the small
launcher files, so each version folder runs its own copy.



https://github.com/user-attachments/assets/beabc33b-0a08-46b8-b79d-c0a63fd8e0d9



## Built-in scripts

| Script | What it does |
|---|---|
| [SaveScript](https://github.com/BrianJr03/save-script) by BrianJr03 | Keeps dated backups (snapshots) of your emulator saves, so a corrupted or overwritten save can be brought back. [More](#savescript) |
| [AynRamScript](https://github.com/asa07-salihg/AynRamScript) by asa07-salihg | Manages memory while a watched app or game is open: drops the file cache when free memory runs low and, in plus mode, turns on the RAM the Thor's power saving parks. [More](#aynramscript) |

## Install

1. Download `thor-script-manager-<version>.apk` from [Releases](https://github.com/BrianJr03/thor-script-manager/releases)
   and install it on the handheld.
2. Open it. On first run it asks for **all files access**, which it needs to install scripts into your Download
   folder. On the Thor, **Grant with root** turns it on directly; otherwise **Open settings** takes you to the switch.
   Then a short tour shows you around (A next, B back, Y skip). Replay it any time from **Settings**.
3. Go to **Browse** and open a script. Pick a release (for AynRamScript also a package: Auto, 16 GB, 12 GB or 8 GB;
   the dialog shows which one matches your RAM) and install it.
4. If it isn't the active script yet, press **Make active**. Then start it from **Active** or with the big buttons on
   the bottom screen: **Start** (for AynRamScript in the Start mode from Settings, Plus unless you change it).

Requires Android 13 or newer. Made for the AYN Thor; other handhelds work through the firmware's Run script as Root
menu (see [Root shell](#root-shell-and-run-script-as-root)).

## Scripts, Browse and the switcher

ThorSM shows one script at a time: the active script. Active, Code, Performance, Settings, Tools, Uninstall and the
bottom screen all follow it.

- **Switcher.** With more than one script, a pill at the top of the rail shows the active script and whether it's
  running. Press A on it to pick another.
- **Browse** lists every built-in script, whether it's active or not. Open one to install, start or delete its
  versions, or press **Make active** to switch to it. Browsing alone doesn't switch.
- **Each script keeps its own** versions, install folder, run history, package choice and release alerts. Live
  memory refresh and the second display apply to the whole app.
- **Buttons come from the script.** Active and the bottom screen show the commands the active script has. The bottom
  screen shows up to four big buttons, with the rest under More….
- **Sections a script can't use are hidden.** SaveScript has no live memory readings or log sessions in Performance,
  for example; its Performance shows its own CPU and memory and a timeline of its log instead.
- **Scripts run side by side.** AynRamScript and SaveScript can both run at once. Only one version of each script
  runs at a time.

## Screens

**Top screen** (display 0): the script switcher, a rail with up to seven sections (A to Z, then Uninstall last) and a
content pane. The rail only shows the sections the active script can use.

| Section | What it does |
|---|---|
| Active | The active script's controls (AynRamScript: Start, Stop, Autostart on/off; SaveScript: Start, Stop, Back up, Autostart on/off), then the active version, the one that ran last, running state, process and autostart. For AynRamScript also the watched apps (Choose apps), the mode (plus/basic) and a live memory strip; for SaveScript the watched emulators (Choose emulators, and each one's games), Snapshots (browse, restore, export and import) and App backups (back up a whole app). |
| Browse | Every script ThorSM supports (AynRamScript, SaveScript): what it does, its repo, the latest release, what's installed, whether an update is out and whether it runs. A opens its page: installed version folders and the GitHub releases with date and notes. A on a release shows its full notes (they scroll with touch or the right stick) and installs it with the package you pick. Install a release and package, start a version, delete a folder, or Make active. Opening a page doesn't switch scripts. |
| Code | Any installed version's scripts, a line at a time: the launcher, the control script, the files the running copy is made from, and the settings example. The bottom screen explains the line you're on: what it does, what it touches in the system, and what the function around it is for. L2/R2 jump 20 lines. |
| Performance | For AynRamScript, its log split into sessions. Charts over time for free memory, file cache, memory pressure and free memory outside Movable, with markers for drops (rule and MB freed), plus passes and blocks given back. A per-session summary and the watched-app sessions. For every script, its own CPU and memory, live, over the last 5 minutes (a SaveScript backup shows as a spike). Read with root only while Performance is on screen. For SaveScript, a timeline of its log (backups, skips, missing saves, restores, copies, syncs, warnings and errors, newest first, one card per day) under a chart of each snapshot's size with restores and syncs marked, and the space its backups take: the total and a bar per emulator with its snapshot count, largest first. |
| Settings | Package to install by default (for scripts with packages), Start mode (Plus or Basic, for scripts with modes), Start without the menu and Notification (AynRamScript 8.8 or later), PC save backups (size limit per game and Steam Cloud games, SaveScript versions that have them), App backups to keep (SaveScript 0.1.8 or newer, `APP_KEEP` in savescript.conf), `More <script> settings` (the script's other settings with no card of their own, for versions whose settings file has them: SaveScript's save states, snapshots to keep, daily snapshots, interval and Azahar's whole SD card; AynRamScript's Plus RAM zone and RAM restore), live memory refresh rate, second display on/off, new release notifications for the active script, root and storage status, install folder, app updates, Replay tour. |
| Tools | The watched-apps picker (AynRamScript), the watched-emulators and games pickers, Snapshots, App backups and Linked games (SaveScript; Linked games needs 0.1.12 or newer) and Report: runs the script's report, shows it, Share, and for AynRamScript, Send device report (opens the script's Device report issue on GitHub, filled in; the full report is also copied for you to paste if needed). |
| Uninstall | What uninstalling the active script does, and the button for it (after a confirmation). Version folders stay. |

**Bottom screen** (the first non-zero display): a compact control panel for the active script, with its running
state, the version, and the script's buttons: up to four big ones, with the rest under More…. For AynRamScript it
also shows the mode, autostart and live free memory and file cache readings; for SaveScript, its own CPU and memory
with a sparkline each (the same readings as Performance, one shared read every 3 seconds while either shows them). After a command, the script's status
line shows under the buttons, with app names in place of package names. While a command runs, it shows about how long it takes (from its last few runs; nothing the first time), and so does Active. It runs in its own task and shares state
with the top screen, so both screens always agree. The navigation bar stays hidden there; swipe up from the bottom
edge to show it for a moment. With a SaveScript version newer than 0.1.7, while a long run goes on (Back up, a
restore, Copy save, an export or import, an app backup), a progress card sits on top of the bottom screen, over the
Code, games picker, snapshot browser and app picker details too: what runs and on what, the phase, a bar and the
amount when SaveScript knows the total, and the time left (or how long it has run). It stays for a few seconds after
the run ends with what was done or why not. ThorSM follows `savescript_progress.txt` only while a run goes on, and
picks up a run that is still going when it opens again. With a version newer than 0.1.7 these run in the background:
the other buttons stay free, and only the commands that need SaveScript's lock wait until the run ends; older versions
run them while ThorSM waits, as before. On a single-screen device the panel sits on the right of the top screen
instead, with the card on top of it. With Second display off in Settings, ThorSM leaves the bottom screen alone; Code
shows its explanations under the code.

## Gamepad

| Button | Action |
|---|---|
| D-pad | Move. Up and Down on the rail move along it without opening anything. Right from the rail enters the content where you last were in that section, Left at its edge returns to the rail (and brings the rail back in full screen). |
| A | Select / activate. On the rail: open the section and go into its content. |
| B / Back | Back, from the inside out: closes a dialog, viewer or a script's page in Browse, leaves full screen, returns from the content to the rail, then from any section's rail to Active. On Active's rail it leaves the app. |
| L1 / R1 | Previous / next section, staying in the content (where you last were in that section). |
| L2 / R2 | Previous / next script (with more than one), without starting or stopping any. In Code: up / down 20 lines instead. In the games picker: up / down 20 games instead. |
| Right stick | Scrolls a release's notes in Browse; push further to scroll faster. |
| Y | Full screen in any section: the rail slides away. |
| X | On an installed version: Delete. On a script in Browse: check it again. On an emulator in Choose emulators: its games. |
| Start | In the watched-apps, watched-emulators and games pickers: back up to Save |

Every control has a visible focus ring. The report viewer scrolls with the D-pad.

## How it works

### Folders and installs

Each script installs into its own folder in Download, with one folder per version:

```
/sdcard/Download/
├── AynRamScript/
│   ├── 8.5-16gb/      one folder per <tag>-<package>
│   └── 8.6-auto/
└── SaveScript/
    └── v0.1.0/        one folder per <tag> (one package for every device)
```

Install steps: download the release zip, unpack the script's folder from it in the app's private cache, rewrite what
`sh` runs in each launcher (a fixed path, or a `find` lookup) to `'<version folder>/<control script>'` and strip CRLF,
then copy the files into the version folder. A reinstall keeps the script's user files (its settings, status, report
and list files). After installing, ThorSM offers to copy the settings file from the active (or last run) version.
Once that and the offer to start the new version are answered, it offers to delete the other version folders (all
ticked; the running version and a manual install are never listed).

**File check.** ThorSM refuses a download whose SHA-256 doesn't match the one GitHub lists for the release, records
the SHA-256 of every file it installs (in its private storage, leaving out the settings, status, list, report and log
files the profile declares), and checks them again before every command: if a file changed, appeared or went missing,
the command doesn't run until you reinstall. A version ThorSM didn't install asks once whether to trust its files.

**Updating AynRamScript.** With ThorSM, update from Browse: it installs the new version next to the old one. AynRamScript
9.1 and later can also update itself (Check for updates in its menu, or `dropcache_update.sh`), which replaces the
files in that version folder. ThorSM accepts such an update when every file matches the official release: before the
next command it reads the folder's `dropcache_files.txt`, downloads that release's zip for the folder's package from
GitHub, and compares each file's SHA-256. ThorSM accepts it if every file matches that release: it records the new
files, points the folder's launchers at it again, shows the folder as the new version (the folder keeps its name), and
notes the update with the next command that finishes. Which version is active doesn't change. If a file doesn't
match, the folder stays blocked until you reinstall, and ThorSM doesn't download that release again until the
folder's `dropcache_files.txt` changes. If GitHub can't be reached, it stays blocked and says so, and the next command
tries again.

The active version can't be deleted. Start another version or uninstall first.

A script's install folder is matched in any case, since shared storage is case-insensitive. Nothing is renamed on
shared storage: the Thor's MediaProvider refuses directory renames from apps.

### Active, last ran and running

- **Active**: with root, the version whose files match the script's running copy (MD5), else the version (and
  package) written in that copy. Without root, the version started most recently.
- **Last ran**: the newest start, from line 2 of each folder's status file (`running (pid N)`) and the app's own run
  history (DataStore), kept per script.
- **Running**: the pid in the script's lock file is alive and its `/proc/<pid>/cmdline` contains the script's match
  word. Without root this shows as unknown.
- **Autostart**: whether `/data/boot_start.sh` contains the script's match word. Both scripts add their own line to
  that file, and ThorSM checks each script's line on its own.

| | AynRamScript | SaveScript |
|---|---|---|
| Running copy | `/data/local/tmp` | `/data/local/tmp/savescript` |
| Files compared (MD5) | `dropcache_body.sh`, `dropcache_tuning.sh` | `savescript_ctl.sh`, `savescript_watch.sh`, `savescript_service.sh` |
| Version | `VERSION=` in `dropcache_body.sh`, package from `TUNING=` in `dropcache_tuning.sh` | `VERSION=` in `savescript_ctl.sh` (release tag `v<VERSION>`) |
| Lock | `dropcache.lock/pid` | `watch.lock/pid` |
| Match word | `dropcache_body` | `savescript_watch` |
| Status file | `dropcache_status.txt` | `savescript_status.txt` |

### Root shell and Run script as Root

On the AYN Thor, ThorSM runs commands through the firmware's `PServerBinder` service (ported from Command Panel's
`VendorRootShell`): service `PServerBinder`, transaction `0`, request `[command, waitFlag]`, reply as UTF-8 bytes. A
command is `sh '<version folder>/<control script>' <command>`, for example
`sh '/sdcard/Download/AynRamScript/8.6-auto/dropcache_ctl.sh' start plus`. Each script's commands are listed under
[AynRamScript](#aynramscript) and [SaveScript](#savescript).

PServerBinder limits, measured on a Thor (firmware 1.0.0.377): it returns only the first line of stdout, cut at 64 KiB,
and a command of much more than 256 characters returns nothing. ThorSM keeps each command short, runs longer ones
from a script in its private files, joins multi-line output into one line (`tr '\n' '\036'`), and reads the log in
60 KB chunks.

Handhelds without `PServerBinder` (Retroid, for example) fall back to the firmware menu. ThorSM shows the exact
launcher to pick, for example:

```
Settings > Handheld Settings > Run script as Root
/sdcard/Download/AynRamScript/8.6-auto/dropcache_run_plus.sh
```

(The menu is called Odin Settings or Thor Settings on some firmware, and sits under Advanced on Retroid.) ThorSM then
watches that folder's status file every 2 seconds, for up to 10 minutes, and updates both screens and the run history
as soon as the script writes to it. A command needs a launcher in the version folder to run this way.

### AynRamScript

[AynRamScript](https://github.com/asa07-salihg/AynRamScript) by asa07-salihg manages memory while a watched app is
open. Commands: `dropcache_ctl.sh start plus|start|stop|report|apps|autostart on|off|uninstall`.

- **Start mode.** ThorSM shows one **Start** button; **Settings > Start mode** picks the mode it runs (`start plus` or
  `start`). **Plus**, the default, is the mode AynRamScript recommends: cache control (drop the file cache when free
  memory runs low while a watched app is open) plus switching on the RAM the Thor's power saving parks, in the zone the
  GPU can use, and giving it back when the app closes. **Basic** is cache control only. If a version folder has no
  launcher for the chosen mode, Start runs the other one. Active shows the mode that runs, read from
  `/data/local/tmp/dropcache.mode`, else the status line, else the last start in the run history.
- **Start without the menu.** From 8.8, `start [plus] nowindow` (or `WINDOW=off` in dropcache.conf) skips the menu
  and starts with the apps and autostart already saved. **Settings > Start without the menu** shows once an installed
  version's `dropcache_ctl.sh` takes `nowindow`. It's on by default: every start ThorSM runs with root on such a version passes
  it and returns at once instead of waiting for the menu. Older versions start as before.
- **Notification.** From 8.8 the script shows a notification while it runs (tap for the menu, swipe to close the
  script). **Settings > Notification** shows when the target version's `dropcache_body.sh` has a `NOTIFY=` line; Off
  writes `NOTIFY=off` into that version's dropcache.conf (started from dropcache.conf.example when missing), On comments
  it out again (`#NOTIFY=off`). Every other line stays, and it applies on the next start.
- **More AynRamScript settings** (in Settings) shows `PLUS_ZONE` (Normal or Movable) and `PLUS_RESTORE` when the version's dropcache.conf or dropcache.conf.example mentions them. Each choice changes only its own line and applies on the next Plus start. The MB limits, `FAST_POLL` and `REREAD_MB` stay in the file, since each package's tuning sets their defaults.
- **Packages.** Each release comes as Auto, 16 GB, 12 GB and 8 GB (`AynRamScript-<package>.zip`; 8.0 names it
  `AynRamScript-8.0-<package>.zip`, and both are recognized). Auto picks its limits when the script starts. The install
  dialog marks the package that matches the device's RAM, using the same limits as Auto: 16 GB from 14,000,000 kB of
  MemTotal, 12 GB from 10,000,000 kB, 8 GB below that. Settings chooses which one the dialog selects first: Auto, or
  the one that matches this device's RAM.
- **Watched apps.** The script only acts while one of these apps is open. The picker (Choose apps, in Active or Tools)
  runs `apps` and lists installed apps by name, with the ones already watched first. Save writes the `APPS=` line in
  `dropcache.conf` (starting it from `dropcache.conf.example` when missing) and offers a restart. Watched apps that are
  no longer installed are left out and dropped from `APPS=` at the next save.
- **The script's window (8.5 and later).** `start` opens AynRamScript's own window (`dropcache_picker.dex`: watched
  apps and autostart), which 8.8 calls the menu, and waits up to 200 seconds for an answer. Up to 8.7 nothing skips
  it; from 8.8 `start [plus] nowindow` or `WINDOW=off` in `dropcache.conf` does (see Start without the menu), and
  `NOTIFY=off` turns off the notification 8.8 shows while it runs (tap it for the menu, swipe it to close the script).
  When the version folder has the window file and the start doesn't skip it, ThorSM runs Start in the background
  (`... start plus > /dev/null 2>&1 &`), asks you to answer the window (the menu, from 8.8), and watches
  `dropcache_status.txt` for the result. With no answer, the script starts by itself with the apps it already watches.
- **Performance** charts `dropcache_log.txt` (AynRamScript) and shows `savescript_log.txt` as a timeline (SaveScript). Without root it reads the last 25 log lines from the status file instead
  of the full log. The script's own CPU and memory come from one read-only root call every 3 seconds while the section
  is on screen: the process its pid file names and every process below it (`/proc/<pid>/stat` and `VmRSS`). CPU is
  the share of all cores, counted in the kernel's clock ticks (100 a second when `getconf CLK_TCK` gives nothing).
  Backup storage makes SaveScript's snapshot list again each time the section opens (quietly, like the snapshot
  browser after a restore) and sums each snapshot's size; without root it sums the last list. With SaveScript 0.1.8 or
  newer it also sums app backups per app (the `APP` lines), with a bar per app under Apps, and the total includes them.
- **Device report.** After Report in Tools, Send device report opens AynRamScript's Device report issue on GitHub with the device, package and report filled in, for you to add how it went and submit. ThorSM also copies the full report to the clipboard, so you can paste it if the page opens without it (or if it was too long for the link and got trimmed). The tour points this out.

A version folder:

```
/sdcard/Download/AynRamScript/8.6-auto/
├── dropcache_ctl.sh          the control script, unchanged
├── dropcache_body.sh         unchanged
├── dropcache_tuning.sh       unchanged
├── dropcache_picker.dex      the script's window (8.5 and later)
├── dropcache_run_plus.sh     launcher, rewritten to run this folder's dropcache_ctl.sh
├── dropcache_run_basic.sh    " (dropcache_run.sh before 8.6)
├── dropcache_stop.sh         "
├── ...                       the other launchers
├── dropcache.conf            your settings (written by the apps picker, offered to the next version you install)
├── dropcache_apps.txt        written by apps, read by the picker
├── dropcache_status.txt      written by the script on every command
└── dropcache_report.txt      written by Report
```

**Launchers.** Up to 8.5, a release ships a launcher for each command (`dropcache_run_plus.sh`, `dropcache_run.sh`,
`dropcache_stop.sh`, `dropcache_report.sh`, `dropcache_apps.sh`, the autostart pair and `dropcache_uninstall.sh`), each
running `sh /sdcard/Download/AYNRAMSCRIPT/dropcache_ctl.sh <command>`. 8.6 ships five (`dropcache_run_plus.sh`,
`dropcache_run_basic.sh`, `dropcache_stop.sh`, `dropcache_report.sh` and `dropcache_uninstall.sh`), and each finds the
control script itself: `sh "$(find /sdcard/Download/ /sdcard/ -maxdepth 3 -name dropcache_ctl.sh ... | head -n 1)"`.
ThorSM replaces the whole path or `find` lookup with the version folder's own `dropcache_ctl.sh`. Without root on 8.6
and later, there is no launcher for apps or autostart: set them in the script's window from `dropcache_run_plus.sh`.

**Manual install.** Shared storage is case-insensitive, so an existing manual install at `Download/AYNRAMSCRIPT` is the
same folder as `Download/AynRamScript`. ThorSM then uses the folder under its name on disk (for example
`/sdcard/Download/AYNRAMSCRIPT/8.4-16gb/`), shows the manual install as "Manual install", can start and stop it, but
never deletes it; the version folders are subfolders next to its files.

**Running copy.** It lives where the script puts it: `/data/local/tmp/dropcache_body.sh`, `dropcache_tuning.sh`,
`dropcache.conf`, `dropcache_log.txt`, `dropcache.mode`, the lock in `dropcache.lock/pid`, and the autostart line in
`/data/boot_start.sh`. Starting a different version stops the running one first; ThorSM asks before doing that.

### SaveScript

[SaveScript](https://github.com/BrianJr03/save-script) keeps versioned backups of emulator saves. Its
[README](https://github.com/BrianJr03/save-script#readme) has the details: emulators, settings, where snapshots go,
how long they're kept, and restore. Commands:
`savescript_ctl.sh start|stop|now all|report|list|games all|games <emu>|restore <emu> <id>|autostart on|off|uninstall`.

- **Snapshots.** A snapshot is a dated archive of an emulator's save files on disk (memory cards, SRAM, PSP save data
  and similar). Snapshots are small and keep working across emulator updates. Save states are left out unless you
  turn them on in SaveScript's settings.
- **Back up** takes a snapshot of every enabled emulator right away. An emulator whose saves didn't change is
  skipped.
- **Start** runs the watcher in the background. It checks the enabled emulators every 5 seconds, takes a snapshot
  shortly after you close one, and takes one every 30 minutes (by default) while one stays open. **Stop** ends it.
- **Autostart** starts the watcher at every boot. AynRamScript's autostart uses the same boot file,
  `/data/boot_start.sh`. SaveScript only adds or removes its own line and leaves the rest of the file alone, and
  ThorSM tells the two lines apart, so both scripts can autostart. If AynRamScript ever drops SaveScript's line while
  rewriting that file, SaveScript's next start puts it back.
- **Watched emulators** (Choose emulators, in Active or Tools) lists every `EMU_` line in the settings, installed
  emulators first with their app's name and icon, and the ones that aren't installed by id. Save writes the
  `ENABLED=` line with the ids you picked (all of them by name when every one is picked) and changes nothing else in
  the file; the watcher picks it up within a few seconds, with no restart. Cancel or B leaves the file alone.
- **Games** (on the Watched emulators card, or Games on a row of Choose emulators) lists an emulator's saves from
  `savescript_games.txt`, which ThorSM has SaveScript write with `games all` (root), or from SaveScript 0.1.7 with `games <emu>` for just that emulator, keeping the others' lines. While the list updates, a progress bar shows over the last list (or a loading indicator when there's none yet), and Save still works. At app start ThorSM doesn't read the games again when the list is less than 10 minutes old. Names come from SaveScript, a PSP
  save's PARAM.SFO, or the memory card's file name; Switch saves show their title id. Tick the games to back up and
  Save: ThorSM writes that emulator's `GAMES_<id>=` line and nothing else. Until an emulator has that line SaveScript
  backs up none of it, so the card shows **Choose games** in gold; the first choice starts with the shared system
  data ticked. Filters (All, Ticked, Unticked, New), a search from 10 games, Tick shown and Untick shown help with
  long lists. New games that aren't backed up are counted on the card. Cancel drops your ticks; B keeps them for the
  next time you open that emulator's games. On the Thor the bottom screen shows the focused game's details.
- **PC games** (GameHub Lite, GameNative and, from SaveScript 0.1.6, DroidDeck, marked PC) are in the same picker. A
  Wine container with two or more games gets a header (Shared 1 to 5, `Container <id>`, or for a local container its
  most likely game, such as Local game · GTA IV, else its short id) showing how many are ticked, and one-game
  containers share an Own containers header. A Steam game's container (GameNative's and DroidDeck's) always gets its
  own header (`Steam game <appid>`), even with one game. DroidDeck also has `Non-Steam game <short id>` for a game
  added by hand, Steam data for its Steam userdata folders (also always a header) and Linux games for its native Linux
  games. A list with a single container stays flat. A on a header ticks or unticks its whole container, and L2/R2 jump
  between headers (20 rows when there are none). Games show their real name when SaveScript finds one, otherwise their
  save folder's name; an engine's or publisher's folder (RenPy, Godot, Rockstar Games) with no real name gets a
  Guessed pill. A Steam game container reads `Steam game · <name>`, and a non-Steam one `Non-Steam game · <name>`,
  when one of its games has a name. A ticked game that's no longer found (its container or save folder is gone) stays
  listed with a Gone pill, so it can be unticked. The row's second line and the details name the container the same
  way; its id is part of the game's ID.
- **PC save backups** (in Settings) shows when the target version's `savescript.conf.example` has a `PC_MAX_MB=`
  line. Size limit per game (10 to 200 MB, default 50) writes `PC_MAX_MB=`; games with bigger saves are listed but
  not backed up. A limit set by hand in the settings file shows as its own choice, and `0` shows as No limit. Back
  up games with Steam Cloud (On by default) writes `PC_STEAM_CLOUD=backup` or `skip`. Each choice changes only its
  own line, choosing what is already set writes nothing, and the watcher picks it up with no restart.
- **More SaveScript settings** (in Settings) shows `STATES`, `KEEP`, `KEEP_DAILY`, `INTERVAL` and `AZAHAR_FULL_SDMC` when the version's savescript.conf or savescript.conf.example mentions them, with the script's default when no line sets them. Each choice changes only its own line, and a value set by hand that the script wouldn't read is flagged so you can replace it. `DEST`, the watcher's timing, `AUTOSTART` and `EXCLUDE_` lines stay in the file.
- **Report** (in Tools) writes `savescript_report.txt`: settings, tools, save folders and the log.
- **Uninstall** stops the watcher, turns autostart off and removes the running copy. Your snapshots and version
  folders stay.
- **Snapshots** (Browse snapshots, in Active or Tools) restores a backup: pick an emulator, then one of its
  snapshots, newest first, with its date, size, files, the emulator's version, the games it holds and badges
  (Pre-restore, Pre-move, Pre-sync, Close, Interval, States, Imported). ThorSM has SaveScript write `savescript_list.txt` with `list` (root) and
  reads each snapshot's `.meta` header as data. Restore asks first (focus starts on Cancel), then runs
  `restore <emu> <id>`: SaveScript checks the snapshot, closes the emulator, keeps your current files in a
  pre-restore snapshot and copies the snapshot back. With a SaveScript version newer than 0.1.7, a restore, a copy, an
  export or an import runs in the background and shows its progress on the bottom screen's progress card. On the Thor the
  bottom screen shows the focused snapshot.
  With SaveScript 0.1.8 or newer, app backups are listed under Apps after the emulators (from the `APP` lines of
  `list`), each app with its backups, newest first, including apps that aren't installed anymore. Restore asks first
  (focus on Cancel), writes `savescript_app_request.txt` and runs `apprestore request` in the background: SaveScript
  backs up the app as it is now, reinstalls the APK from the backup if needed (an older version is allowed) and puts its
  data, Android/data, obb and permissions back.
- **Copy save to…** (X on a GameHub Lite, GameNative or DroidDeck snapshot) copies one game's save from that snapshot
  into another PC app (GameHub Lite, GameNative or DroidDeck), or another container of the same app. It doesn't offer
  DroidDeck's Linux games (their saves can't go into a Windows container) or its Steam data (each app has its own
  Steam account id); Restore still puts both back. Pick the game, the app and the container (those that already have
  the game first, marked Has this game), then review: each file is New, Overwrite, Same or Target newer, with the
  target files it leaves alone, and warnings for Steam Cloud, a running app and a profile folder that differs (pick
  the target's). ThorSM writes `savescript_move_request.txt` and runs `move request plan` (root) for the review and
  the container list, then after a confirmation `move request`: SaveScript closes the target app, keeps its saves in a
  pre-move snapshot and copies, deleting nothing. Both write `savescript_move.txt`, which ThorSM reads as data.
- **Export and import** (SaveScript 0.1.6 or later) move a snapshot to another device. Select on a snapshot (or
  Export in the restore question) exports it to `Download/SaveScript-export` as a `.savescript.tar` to share or copy.
  On the other device, Import (in Snapshots) lists the files in Download and `Download/SaveScript-export`, or Browse
  files… picks one (copied in first when it's on Drive or an SD card). The review shows where it came from, its games,
  the app it goes to and, for Eden, the profile; Import then adds it to the list as Imported. Nothing is restored
  until you restore it. ThorSM writes `savescript_export_request.txt` or `savescript_import_request.txt`, runs
  `export request`, `import request plan` and `import request` (root), and reads `savescript_transfer.txt` as data.
- **App backups** (Back up an app, in Active or Tools; SaveScript versions that have `APP_KEEP` in `savescript.conf.example`; an older one shows "This needs a newer SaveScript. Update it in Browse." on the card) backs up a whole app
  you installed: its APKs, its private data and its `Android/data` and `obb` folders, to `_apps` in the snapshots
  folder. These backups hold the app's private data, sign-ins included. The picker lists every user app (ThorSM
  runs `applist` with root and reads `savescript_apps.txt`) with its name, icon, size and last backup; filters,
  search and L2/R2 work as in the games picker, and ThorSM itself and apps that share their user id are listed but
  can't be picked. The confirmation (focus starts on Cancel) gives the size and the free space, and for GameHub Lite
  and GameNative, Skip game installs (on by default). The backup runs in the background (`appbackup request`,
  reading `savescript_app_request.txt`) while ThorSM follows `savescript_progress.txt`: phase, amount and time
  left, on the shared progress card. It can't be stopped once started. On the Thor the bottom screen shows the
  focused app's size per part.
- **Linked games** (in Tools; SaveScript 0.1.12 or newer, found by its `VERSION` line and `SYNC` or `SYNC_` lines
  in the version's `savescript.conf` or `savescript.conf.example`) keeps one Switch 2 game's save the same in Banana Native and
  Asterwake. After you close either app, SaveScript copies that game's save into the other one, after keeping the
  save it replaces in a Pre-sync snapshot. If the other app is open, it waits until it closes. Link a game lists
  the games with a save in either app and shows which save goes where. With a save in both, the two sit side by
  side and the user picks one (none is preselected); a pick under half the other save's size shows a warning, and
  only after Copy it anyway does the request carry `FORCE 1`. Link writes a
  `SYNC_<id>="bananative=<title id>|asterwake=<title id>"` line, adds the title id to both apps' `GAMES_` lines,
  turns both on in `ENABLED=` and runs `sync request` (reading `savescript_sync_request.txt`) for the first copy.
  Each row reads `savescript_sync.txt` (`sync status`) and shows In sync, Syncing, Waiting for app to close, Needs
  a look, Failed (with why, and Sync now) or Paused. When both apps have new progress, or the save to copy looked
  smaller than the other (`conflict shrink`), nothing is copied: Choose save shows each side's last played time and
  size, and the save you keep goes into the other app (a smaller-looking one after the same warning). Undo last sync
  gives the other app back that game's save from before the last sync. Pause comments the line out and Unlink
  removes it; neither touches a save. SaveScript posts a notification while it syncs (`SYNC_NOTIFY`).

Its settings live in `savescript.conf` in the version folder; without one, the values in `savescript.conf.example`
apply. The first save in Watched emulators creates `savescript.conf` as a copy of the example, comments and all, with
only the `ENABLED=` line changed. Its launchers find `savescript_ctl.sh` with `find`, like AynRamScript 8.6, and ThorSM rewrites them the same
way.

| Top screen | Bottom screen |
|---|---|
| ![Active](docs/screenshots/active.png) | ![Control panel](docs/screenshots/panel.png) |
| ![Browse](docs/screenshots/browse.png) | ![AynRamScript's page in Browse](docs/screenshots/versions.png) |
| ![Code](docs/screenshots/code.png) | ![What this line does](docs/screenshots/code-explanation.png) |
| ![Performance](docs/screenshots/performance.png) | ![Watched apps](docs/screenshots/apps.png) |
| ![Uninstall](docs/screenshots/uninstall.png) | |

![Code in full screen](docs/screenshots/code-fullscreen.png)

## Permissions

| Permission | Why |
|---|---|
| `MANAGE_EXTERNAL_STORAGE` (all files access) | Install each script into its folder in Download (where Run script as Root can pick the files) and read the status and report files there. Requested on first run. With the root shell, "Grant with root" sets the appop in both package and uid mode, like the Settings toggle (MediaProvider checks the package mode). |
| `INTERNET` | The GitHub releases API (public, no auth, 60 requests an hour) and the release zips, for each script and for ThorSM itself. |
| `POST_NOTIFICATIONS` | Only when New script releases is turned on in Settings, which is set per script: a notification when a new release of that script is out. ThorSM checks GitHub every 6 hours in the background (WorkManager, only with a network), and tapping the notification opens that script's page in Browse. |
| `QUERY_ALL_PACKAGES` | Names and icons in the app backup picker, which lists every app you installed, not only those with a launcher icon. ThorSM is sideloaded, not on Play. |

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
| `data/profile/` | One `ScriptProfile` per built-in script (`AynRamScriptProfile.kt`, `SaveScriptProfile.kt`), listed in `ProfileRegistry.kt`: its repo, zip layout, launchers, commands and running copy. `ProfileCapabilities.kt` decides which sections and cards a script shows. |
| `data/log/DropcacheLogParser.kt` | Pure Kotlin parser for AynRamScript's log: lines to events and sessions. Tested against the real logs from AynRamScript's `research/data` (`app/src/test/resources/logs`). |
| `data/install/` | Version folders, the installer and the launcher rewrite (tested with the real 8.3 and 8.6 zips). |
| `data/integrity/` | The file check: SHA-256 records of each version folder, the check before every command, and the trust question. |
| `data/script/` | Script file names, command lines, packages, status file and root probe parsers. |
| `data/root/` | `VendorRootShell` (PServerBinder) and a suspending wrapper. |
| `domain/ActiveResolver.kt` | Decides active and last ran. |
| `data/ScriptRepositories.kt`, `data/ScriptRepository.kt` | One repository per script: the shared state both screens show; polls while visible, runs commands, watches the status file. |
| `ui/CommandPlacement.kt` | Which of a script's commands become buttons, in what order, and which go under More…. |
| `ui/focus/GamepadFocus.kt` | `focusControl`, `FocusedBounds`, `paneDpadNavigation` ported from Command Panel. |
| `ui/focus/RightStickScroll.kt` | Right-stick scrolling: the activity and each dialog feed the stick in, and the scrollable shown last (`RightStickScrollTarget`) follows it. |
| `data/code/ShellExplainer.kt` | Explains script lines for any script and version: shell patterns, what a line touches in the system, and a curated description of each AynRamScript function and setting, falling back to the author's own comment above a function. Tested against the real 8.3 scripts. |
| `ui/top`, `ui/panel` | Top screen (switcher, rail and sections) and the bottom control panel (`PanelActivity`, in its own task). |

## Credits and license

- [AynRamScript](https://github.com/asa07-salihg/AynRamScript) by asa07-salihg (MIT up to 9.0, GPL-3.0 from 9.1) is
  one of the scripts this app manages. The unit tests use its real logs from `research/data` and its 8.3 and 8.6
  `auto` release zips (`app/src/test/resources`), MIT versions redistributed under their MIT license.
- [SaveScript](https://github.com/BrianJr03/save-script) (MIT) is the save backup script this app manages.
- The PServerBinder root shell, display topology and gamepad focus helpers are ported from
  [Command Panel](https://github.com/BrianJr03/command-panel).

Thor Script Manager is licensed under the [GNU General Public License v3.0](LICENSE).
