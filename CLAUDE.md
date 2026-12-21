# ThorSM project instructions

Global rules in `~/.claude/CLAUDE.md` apply.

## Board

- Linked repos: `BrianJr03/thor-script-manager` and the sibling `BrianJr03/save-script` (SaveScript, cloned at `../save-script`). Tickets for both go on the same board.

## UI rules

- Rail sections stay in **A to Z order, with Uninstall last** (today: Active, Browse, Code, Performance, Settings, Tools, Uninstall). A new or renamed section goes in its alphabetical slot. The order of `TopSection` entries drives the rail, L1/R1 stepping and the tests, so keep the enum sorted.

## AynRamScript upstream check

- **Last checked: 9.4** (2026-12-20, folder lock; ThorSM unlocks before changes and locks on start, #211 #213 #214).
- At the start of every session (and every stand-up), run `gh release view -R asa07-salihg/AynRamScript --json tagName,publishedAt` and compare it with the last checked version. If it's the same tag with the same asset dates, say nothing.
- If it's newer (or its assets were re-uploaded), do a quick read-only code check: download the `auto` zip of the new release and of the last checked one into separate new folders in the scratchpad and diff them. Look at what ThorSM depends on (`AynRamScriptProfile.kt`, `DropcacheLogParser.kt`, `LogModels.kt`, `integrity/`): file names in the zip and `dropcache_files.txt`, `dropcache_ctl.sh` commands, `dropcache.conf` keys, status and log line formats.
- Tell the user the new version, what changed and whether ThorSM needs changes (with the files to touch). Don't change code or install anything without asking. Then update the "Last checked" line here.

## Release

- Ships from: `main`, directly (feature work goes through PRs, the release commit doesn't).
- Cut: push the `versionName` change to `main` (starts an early-access build), then `gh workflow run build-release.yml --ref main -f create_release=true -f release_tag=v<version> -f release_name="Thor Script Manager <version>"`. The release body is `RELEASE_NOTES.md`.
- Version: `versionName` / `versionCode` in `app/build.gradle.kts`; commit `chore: release <version>`.
- Build check: `./gradlew testDebugUnitTest lintDebug`.
- Hotfix: workflow upload mode (`create_release=false`, `release_tag=v<version>`).
- Install: app id `jr.brian.thorsm` (debug `.debug`), Thor serial `114202`. Local release signing from `keystore.properties`.

## Release notes

- Two files, both kept:
  - `CHANGELOG.md`: Keep a Changelog (`## [Unreleased]`, `### Added` / `### Changed` / `### Fixed`). Every user-facing commit adds its entry under `## [Unreleased]` in the same commit.
  - `RELEASE_NOTES.md`: the current release only (`Thor Script Manager <version>` then plain bullets). The `build-release.yml` workflow uses it as the GitHub release body (`body_path`). Rewritten at release time from that version's changelog section.
- Version: `versionName` in `app/build.gradle.kts`; at release, `## [Unreleased]` becomes `## [<version>] - <date>` (commit `chore: release <version>`).

## Squad

- Board: **#6** "ThorSM" (owner `BrianJr03`), https://github.com/users/BrianJr03/projects/6. Shared with SaveScript (`../save-script`).
- Base branch: `main`. Tickets on `feature/<N>-<slug>` / `fix/<N>-<slug>` with a PR to `main`.
- Build + test: `./gradlew testDebugUnitTest lintDebug assembleDebug`.
- Verification: adb scripts on the Thor (serial `114202`, both screens). Ask before installing on the device or running anything that writes to real saves or scripts.
