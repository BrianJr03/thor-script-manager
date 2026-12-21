# Changelog

## [Unreleased]

## [1.15.0] - 2026-12-20

### Added
- Versions: a Locked label shows when AynRamScript has locked a version's folder.

### Changed
- With AynRamScript 9.4 or later, starting the script from ThorSM locks its folder, so no other app can change the files that run as root.

### Fixed
- Settings save again when AynRamScript has locked its folder.
- Deleting, reinstalling or updating a version works again when AynRamScript 9.4 has locked its folder. ThorSM unlocks the folder first, and says so if it can't.
- The active version is right again when two folders hold the same AynRamScript version: ThorSM asks the script which folder it was started from (AynRamScript 8.8 or newer).

## [1.14.1] - 2026-12-20

### Fixed
- AynRamScript always runs from the folder ThorSM installed and checked, even if a newer copy is somewhere else on storage.

## [1.14.0] - 2026-12-17

### Added
- SaveScript's save sync messages (syncing, ready, close the app to get your latest save, conflicts) now show as a toast (needs SaveScript 0.1.13 or newer).
- Linked games: linking or resuming a game asks to allow ThorSM's notifications, since Android hides the sync messages while they're off. Linking works either way, and while they're off the card says so with a button to open ThorSM's notification settings.

### Changed
- A new app icon: the Thor's two screens, a script prompt on top and a meter below. It also works as a themed icon on Android 13.

## [1.13.0] - 2026-12-17

### Added
- Tools: a new Linked games card links a Switch 2 game across Banana Native and Asterwake, so its save follows you whichever app you play in. Pick the game (it can have a save in just one app), check which save is copied, and Link. When both apps have a save, they're shown side by side and neither is picked for you: you choose which one to keep. If it looks much smaller than the other app's save, ThorSM warns you and copies it only after you confirm. Linking also backs the game up in both apps and turns both on in Watched emulators. Each linked game shows whether it's in sync, waiting for an app to close, or needs a look. When both apps have new progress, or the save about to be copied looks smaller than the other app's, nothing is copied until you choose which save to keep. Undo last sync puts back the save the other app had before, for that game only, and Sync now tries a failed sync again. Pause or Unlink a game any time; unlinking never deletes a save (needs SaveScript 0.1.12 or newer).
- Performance: the SaveScript timeline shows save syncs between Banana Native and Asterwake, a sync waiting for an app to close, and a sync held because both apps have new progress (needs SaveScript 0.1.11 or newer).
- Snapshots: the safety snapshot a sync takes before copying a save in is labeled Pre-sync.

## [1.12.0] - 2026-12-15

### Added
- Settings: a new More SaveScript settings card (More AynRamScript settings for AynRamScript) for script settings ThorSM had no place for yet. SaveScript: save states, snapshots to keep, daily snapshots, snapshots while an emulator is open, and all of Azahar's SD card. AynRamScript: the Plus RAM zone and giving RAM back after the game. It shows only the settings your version reads, and a change touches only that setting's line in the version's settings file.
- Performance: SaveScript now shows a timeline from its log, newest first: backups, skips, missing saves, restores, copies, warnings and errors, each with a colored dot, and emulators and apps by name (an id shows as it is when ThorSM can't name it). A chart above it shows the size of each snapshot you still have, with restores marked.

### Fixed
- Picking a script right after ThorSM opens could, rarely, not show until the next settings change.
- DroidDeck's native Linux games now show as Linux games instead of "linux", and Copy save to… no longer offers them, since their saves can't go into a Windows container (Restore still puts them back).
- Status tags like Not installed and Running stay on one line at large font sizes on a narrow screen, instead of wrapping into a circle or squeezing the name next to them.
- Copy save to… no longer offers DroidDeck's Steam data, which SaveScript won't copy since each app has its own Steam account id (Restore still puts it back).
- Rail labels like Performance stay on one line at large font sizes, shrinking to fit instead of breaking mid-word.

## [1.11.0] - 2026-12-14

### Added
- SaveScript: Snapshots now lists your app backups under Apps, next to the emulators, with each backup's date, size and version. Pick one to restore the app, even if it isn't installed anymore. A backup of the app as it is now is taken first (needs SaveScript 0.1.8 or newer).
- Performance > Backup storage now counts app backups too, with a bar per app, and the total includes them.
- Settings: choose how many backups SaveScript keeps of each app (3 unless you change it).

### Changed
- Browse lists SaveScript first.

### Fixed
- Performance shows AynRamScript 9.1's memory drops in full, including the Normal free memory.
- Performance shows games that run in a second process under their app's name.
- Updating AynRamScript from its own menu no longer locks that version in ThorSM. If the new files match the official release, ThorSM shows it as the new version and lets you know.

## [1.10.0] - 2026-12-14

### Added
- SaveScript: back up a whole app you installed. Press Back up an app in Active or Tools, pick the app, and it backs up in the background, with its progress and time left on the bottom screen. For GameHub Lite and GameNative you can skip the games installed inside them.

### Changed
- SaveScript: Back up, Restore, Copy save, Export and Import now run in the background and show their progress and time left on the bottom screen, so Start and Stop stay free (needs SaveScript 0.1.8 or newer).
- On a fresh install, ThorSM opens on SaveScript. Switch to AynRamScript any time from the script switcher.

### Fixed
- Choose emulators no longer squeezes emulator names to one letter per line on a single screen. The Games button moves under the emulator when there isn't room beside it.
- With SaveScript 0.1.8, Back up, Restore and Export no longer leave ThorSM saying the version's files changed and to reinstall it.
- App icons no longer stay on the previous app when the app shown changes.

## [1.9.2] - 2026-12-12

### Added
- Performance now shows SaveScript, with a live graph of how much CPU and memory it uses. A backup shows as a spike.
- Performance shows how much space SaveScript's backups take, per emulator and in total.
- The bottom screen shows SaveScript's CPU and memory use, live, where AynRamScript shows its memory card.
- AynRamScript's Performance section adds the same CPU and memory graphs.

## [1.9.1] - 2026-12-12

### Added
- With more than one script, L2/R2 switch to the previous or next script without opening the switcher. In Code and the games picker they still jump.

### Fixed
- The script switcher at the top of the rail no longer flashes white when L1/R1 changes section.

## [1.9.0] - 2026-12-12

### Added
- AynRamScript: after running Report in Tools, press Send device report to open the script's Device report issue on GitHub, already filled in. The full report is always copied too, for you to paste if needed. The tour points this out too.
- After installing a new version, ThorSM offers to remove your previous versions in one go: untick any you want to keep, then press Delete.

### Changed
- SaveScript: an emulator's games list now updates only that emulator, in seconds instead of almost a minute, so Back up, Restore and Copy save wait far less behind it (needs SaveScript 0.1.7 or later). ThorSM doesn't read the games again at app start when the list is less than 10 minutes old.
- SaveScript: the games list shows a progress bar while it updates, and a loading indicator when there's no list yet. You can save your picks while it updates.

## [1.8.0] - 2026-12-11

### Added
- SaveScript: in Snapshots, export a snapshot to a file and import it on another device (needs SaveScript 0.1.6 or later).
- SaveScript: DroidDeck shows as a PC app, its games grouped as Steam games, non-Steam games and Steam data (needs SaveScript 0.1.6 or later). In DroidDeck and GameNative, every Steam game now shows under its own Steam game header.

### Fixed
- SaveScript: a PC game kept in several save folders is named once when you restore a snapshot, not once per folder.
- The app update dialog shows the whole release notes, and they scroll (right stick too), like a script update.

## [1.7.0] - 2026-12-11

### Added
- SaveScript: pick which PC games' saves are backed up (GameHub Lite and GameNative), grouped by container (needs SaveScript 0.1.5 or later).
- SaveScript: PC games show their real names when the apps' own files have them, and GameNative Steam containers say which game they hold.
- SaveScript: in Settings (PC save backups), choose the size limit per PC game and whether games with Steam Cloud are backed up.
- SaveScript: copy a PC game's save to another app or container, with a preview and a safety snapshot.
- While a command runs, the controls show about how long it takes, based on its last few runs.

## [1.6.0] - 2026-12-10

### Added
- A short tour shows you around ThorSM the first time you open it; replay it any time from Settings.
- AynRamScript 8.8 or later starts without its menu; turn the menu back on in Settings (Start without the menu).
- Turn AynRamScript's notification on or off in Settings (8.8 or later).

### Fixed
- Pressing down no longer skips options and jumps to the bottom of a page.
- A button that turns itself off while you're on it, like Check for updates, keeps the controller focus.
- Dialogs open with the right button selected (Cancel first when the choice can't be undone), and closing one takes you back where you were.
- Tools and Snapshots: the D-pad lands on the right item while lists load, and Left from the report goes back to the side menu.
- The bottom screen starts on its first button, or on the script list when nothing is installed yet.
- Refresh on a script's releases and Reload in Performance are no longer skipped when moving up and down.
- Code: Left from the explanation under the lines goes back to the side menu.
- Closing the update or trust prompt takes you back to where you were.
- Choose apps no longer hangs on "Getting the app list" when root access is denied or canceled; it says why and lets you try again.
- Performance ends a session when AynRamScript is closed from its notification.
- The bottom panel no longer says the script is running after you stop it from AynRamScript's menu or notification.

### Changed
- AynRamScript has one Start button; pick Plus or Basic in Settings.
- Every card in Settings spans the full width, so they line up.
- Sections remember where you were when you come back.
- L1 and R1 keep you in the section's content.
- Moving through the side menu no longer opens every section; press A to open one.
- The control you're on is easier to see and looks the same everywhere, and a selected choice still shows clearly when you're on it.

## [1.5.0] - 2026-12-09

### Added
- Restore a SaveScript backup from ThorSM: pick an emulator and a snapshot, confirm, and SaveScript puts it back after saving your current files.

### Changed
- A backup that's busy or still settling now shows as a warning with what to do, not as done.

### Fixed
- Back up no longer says it failed when it worked.

## [1.4.0] - 2026-12-09

### Added
- ThorSM can now install and run SaveScript, which keeps versioned backups of emulator data, next to AynRamScript.
- The bottom screen shows every script and whether it's running, and switches scripts from there.
- ThorSM now tells you when a script stopped unexpectedly, can start it again with one tap, and can restart it for you.
- SaveScript has a Watched emulators section to choose which emulators it backs up.
- Release notes in Browse show in full and scroll with touch or the right stick.
- Choose which games SaveScript backs up for each emulator.
- The bottom screen says when games aren't backed up yet.
- The bottom screen's script list shows when SaveScript's games need choosing.
- After installing a new version, ThorSM tells you the old one keeps running until you start the new one, and offers to start it, or hide the notice until a newer version.
- ThorSM checks that a script's files haven't changed since it installed them before running them as root, and checks downloads against the release.
- A version ThorSM didn't install, like one copied by hand, asks once whether to trust its files.

### Changed
- Versions is now Browse: see every script ThorSM supports with its latest release, and open one to install or manage its versions.
- The dark theme's accent is now ice blue instead of purple.
- The script's status shows app names instead of package names.

### Fixed
- The rail no longer cuts off its last section when the script switcher is showing.
- Files picked in Run script as Root now work for AynRamScript 8.6 and later. Reinstall a version installed before this fix to repair its files.
- Start for AynRamScript 8.5 and later no longer leaves ThorSM waiting: it says to answer the script's own window and shows the result once you do.
- Settings, storage access, the report card and the copy-settings prompt now name the script you're using and its own files instead of always AynRamScript.
- Sharing a report now works for every script.
- The share sheet now shows a preview of the report.
- The bottom screen no longer shows the white navigation bar; swipe up from the bottom edge to bring it back.
- SaveScript's games list is ready at launch, whichever script is selected.
- Start again uses the mode the script was running in, also after a boot start.
- Tapping Active in the rail always opens it.

## [1.3.0] - 2026-12-08

### Added
- Settings can turn on a notification for new AynRamScript releases. ThorSM checks every few hours, even when closed, and the notification opens Versions.

## [1.2.0] - 2026-12-08

### Added
- Start in the watched apps picker scrolls back up to Save.
- Settings can turn the second display off, leaving the bottom screen to other apps. Everything ThorSM shows there is also on the top screen.

### Fixed
- Moving through the rail no longer flickers: the old section's title stays out of the new one, and a section you already opened shows its contents right away instead of a blank state first.

## [1.1.0] - 2026-12-08

### Added
- ThorSM checks GitHub for its own updates and installs them in one step (Settings, App updates).

### Changed
- Active opens with the watched apps and the controls for the installed version, before the details.
- The Watched apps card shows the icons of the first eight watched apps next to Choose apps.
- In Tools, Watched apps comes before Report.
- Uninstall has its own section, last on the rail, with a short note on what it does.
- Y is full screen in Versions too, like every other section.

### Fixed
- Pressing A on a button that opens another view (View last report, Choose apps) no longer jumps to Active.

## [1.0.0] - 2026-12-08

### Added
- Install any AynRamScript release from GitHub, each version in its own folder in Download/AynRamScript.
- Start plus, Start, Stop, Report, autostart and uninstall from the app, on the top screen or the bottom screen panel.
- See which version is active, which ran last, and whether it is running.
- Performance charts for free memory, file cache and memory pressure, with each drop and plus pass marked.
- Pick the apps the script watches by name, then restart it in one step. Apps that aren't installed are left out.
- Handhelds without the root shell show which file to pick in Run script as Root and update when it runs.
- Full gamepad control: D-pad, A, B, L1/R1 for sections, Y for full screen in any section, X to delete a version. Moving along the rail opens each section.
- Read any installed version's scripts line by line, with each line explained on the bottom screen.
