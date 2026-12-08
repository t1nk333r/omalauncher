# Omalauncher

An Android home screen with the look of [Omarchy](https://omarchy.org), and an
optional Arch Linux ARM system next to your phone apps. Omalauncher runs the
system under proot, without root, and is its Wayland compositor: every Linux
window opens as its own Android task, with its own card in Recents.

<a href="https://play.google.com/store/apps/details?id=dev.omalauncher"><img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" alt="Get it on Google Play" height="80"></a>

![The home screen in twelve Omarchy themes, each with different widgets](art/collage.png)

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/01.png" width="24%" alt="Screenshot">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/02.png" width="24%" alt="Screenshot">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/03.png" width="24%" alt="Screenshot">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/04.png" width="24%" alt="Screenshot">
</p>

- **Themes**: all 23 Omarchy themes, with their wallpapers, applied to the
  launcher and to the Linux apps, plus the community themes from
  [omarchy.org/themes](https://omarchy.org/themes/), or your own in
  `~/.config/omarchy/themes`
- **Widgets** written in OWL, a small declarative language you can edit on the
  phone, plus a [widget store](https://github.com/SimonSchubert/omarchy-widgets)
- **Linux, optional**: pacman and the AUR, Linux apps in their own windows,
  terminal widgets, a file manager, and opt-in GPU acceleration on Mali and Adreno 6xx+ GPUs
- **Coding agents**: the bar at the bottom sends a prompt to Claude Code, Codex,
  Copilot, opencode and others, which open in a terminal
- No account, no ads, no tracking

Needs an arm64 phone with Android 10 or newer. Without Linux, the launcher still
has the themes, wallpapers, Android apps and the widgets that don't run commands.

## Using it

Swipe up on home to browse the app drawer without opening the keyboard. Swipe down to open search and the agent prompt with the keyboard. Settings › gestures sets either swipe to the app drawer, search, or nothing, and swiping down can pull down the notification shade instead.

Home's bottom holds a dock of up to five apps (long-press an app › add to dock, select several and add them, or drag an app from home onto it; drag a dock app up onto home to move it out) and, optionally above it (style › pill), a pill that does what swiping down does: search, notifications or apps. The prompt bar appears with the app panel. Settings › style › home screen shows or hides apps' names on home, switches the strip between the dock, recent apps and nothing, sets the dock boxed or bare and small or large, shows or hides the pill, keeps the prompt bar on home, and sets the grid's rows (9 by default, or auto; tiles below the last row move up or to the next page).

The drawer can sort by name, most used or newest, with a letter rail to jump through it, a row of the apps used most, and a dot on apps just installed. Settings › style › app drawer also sets its columns, icon size, names, headings or one list, and how much of home shows through it, blurred or not. Long-press an app for **customize**: your own name and icon for it (on home and in the dock too) and a drawer group, your own section above the lists. Drag an app from the drawer straight onto home or the dock. Hidden apps can be locked behind the fingerprint.

Long-press an app in the drawer to hide it or to select several, then add them all to home or hide them together. Hidden apps leave the drawer, search and the recent apps strip (the dock keeps the apps you put in it); the drawer's show hidden switch lists them again, dimmed, to unhide.

The bar: the one input at the bottom of the home screen opens apps and asks
coding agents. Focusing it opens the list of Linux and Android apps; typing
narrows the list, and Enter opens the highlighted app or sends the text to the
agent. Short queries that name an app open it, sentences go to the agent; Tab
and the arrow keys move the highlight. Tap the agent's name to pick another
installed one; the choice is saved in `~/.config/omalauncher/agent`. Hold the mic to talk and release to send, or tap it to dictate
into the field. Speech is recognized by Android (on the device when the phone
supports it), so only text reaches Linux.

Long-press empty home space to see **running windows**. Each live Linux window
has its current title and a distinct number; tap it to return to that window,
even if its Android Recents card is missing. This does not start another app
or terminal session. Embedded terminal widgets are not listed. Windows whose
Linux app has exited cannot be recovered this way.

The app drawer is a widget too, `drawer.owl` in the widgets folder, so an
agent can rewrite it. Here Grok sorts it into folders:

<img src="art/drawer-folders.webp" width="360" alt="Grok rewrites drawer.owl, and the app drawer opens sorted into folders">

### The `omalauncher` command

Scripts and agents in Linux reach the phone through `omalauncher`:

```sh
omalauncher location          # approximate {lat, lon, accuracy, time}
omalauncher calendar 7        # the events of the next 7 days (14 if not given)
omalauncher battery           # level, charging, temperature, health...
omalauncher airpods anc       # the connected AirPods: read them, or change a mode or setting
omalauncher notify "build done" "all tests passed"
omalauncher share report.pdf  # Android's share sheet, for you to pick an app
omalauncher folders           # the phone folders you let Linux reach
omalauncher ls Camera         # what's in one
omalauncher get Camera/IMG_1.jpg .          # copy from one into Linux
omalauncher put report.pdf Documents        # and back
omalauncher pick              # Android's file picker; what you pick is copied to ~/Downloads
omalauncher devices          # the other phones and Omarchy computers that sync with this one
omalauncher version           # the launcher's version and the commands it has
```

It prints JSON and only uses what the launcher was already allowed: it never
asks for a permission itself. Exit codes: 1 nothing to say (no location fix
yet, no AirPods connected), 2 wrong arguments, 3 the launcher isn't allowed
it, 4 the launcher isn't running or didn't answer. `omalauncher --help` has the details. The
coding agents are told about it, so you can ask one to tell you when a long
task is done. `phone`, its name before 0.20, still works.

### Phone files

The launcher asks for no storage permission. Linux has `/sdcard`, but Android
shows it only the files Linux saved there itself: what it puts in
`/sdcard/Download` or `/sdcard/Documents` (pictures in `/sdcard/Pictures`), your
other apps see too (Android 11 and newer). For your own photos, downloads and
documents, add folders at the top of settings, permissions, in Android's folder
picker. Files shows them under "phone folders", where you can open, copy, move,
rename and delete files and copy them to and from Linux; agents reach them
through the `omalauncher` commands above. Android keeps the access until you
remove the folder there.

Files also get into Linux from Android's share sheet: while Linux is installed,
other apps' share sheets list **Linux**, and what you share there is saved in
Linux's `~/Downloads`, where `omalauncher pick` saves what you pick. A link or
text becomes a small `shared-<date>-<time>.txt` file.

Touch input in Linux windows: tap is a left click, long press is a right
click, drag scrolls; apps with touch support (foot, GTK) get real touch.
Tern has a dedicated mapping: drag to scroll, pinch to change font size, and
hold then drag to select text. For adjacent tabs, start a horizontal swipe just
inside either side of the window (24–56 dp from the edge); swipe left for next
or right for previous. The outer Android-back edges stay reserved. This uses
Tern's default keyboard bindings; remapped shortcuts may change these actions.

### Keyboard and gamepad

| Keys | Where | What it does |
| --- | --- | --- |
| Super+D | home | the app drawer |
| Super+T | home | a terminal |
| Super+Down | home | the swipe-down panel |
| Super+1..9 | home | home pages |
| Super+W | Linux window | close it |
| Super+Esc, gamepad B | Linux window, terminal tile | leave it without closing it, since Esc itself is theirs (the gamepad's buttons stay the launcher's) |
| Arrows, Tab, D-pad | home, drawer, panels, widgets | move between tiles and what takes taps, past the first or last tile to the next page |
| Right / Left | widget | into its own buttons / back out to its tile |
| Up | the bar | back to the tiles, or into the open drawer |
| Enter (A) | tile | open it; on a terminal tile, go into it, then type into it or restart it once it has exited |
| Menu, or hold Enter | tile | long-press it, which selects a home tile for editing |
| Esc (B) | drawer, panel, widget screen | close it, like Back |
| Arrows, Page Up/Down | long text (a license, a file being shared) | scroll until it has all been shown, a screenful at a time with Page Up/Down |
| Enter, then arrows | pages screen | pick a page up by its ≡ and move it, until Enter or Esc puts it down |
| Menu | notification in the swipe-down panel | dismiss it |

Android keeps Super on its own, Super+Space, Super+A and Super+Enter for
itself, so Omarchy's Super+Space and Super+Enter can't be used.

The keys above the soft keyboard in terminals are the widgets folder's
`keybar.owl`, which you or an agent can change (its `docs/keybar.md`).
This phone build also reads `terminal.extra-keys` in
`~/.config/omalauncher/style/style.toml`, in Termux's extra-keys format; while
it's set, its keys stand in for keybar.owl's, in settings › style's terminal key
bar gaps and border width:

```toml
[terminal]
extra-keys = '[[ESC, TAB, CTRL, ALT, {key: LEFT, popup: {macro: "ALT b", display: "word"}}, DOWN, UP, RIGHT], [/, -, HOME, END, PGUP, PGDN, PASTE]]'
```

For coding agents, a layout with dedicated multiline, reverse-tab and word
navigation keys avoids having to latch a modifier for each command:

```toml
[terminal]
extra-keys = '[[ESC, CTRL, ALT, SHIFT, {macro: "SHIFT ENTER", display: "S↵"}, {macro: "SHIFT TAB", display: "S⇤"}, {macro: "ALT b", display: "←word"}, {macro: "ALT f", display: "word→"}], [TAB, ENTER, LEFT, RIGHT, UP, DOWN, BKSP, PASTE]]'
```

The shortcuts send real key chords, not typed escape characters. Shift+Enter
needs the terminal and application to support modified Enter (foot and coding
agents supporting the Kitty keyboard protocol do); Alt+B and Alt+F move by
words in readline-style shells and in Pi's editor. The plain Tab, Enter and
arrow keys remain available in the second row.

Tap ctrl, alt or shift for the next key, or hold it to lock it; modifier
keys show NEXT or LOCK, and the next key shows its active chord (⌃/⌥/⇧).
Swipe a key up and release to send its popup, with the chosen action shown
on the keycap and a brief confirmation after release. Dragging off to the
side cancels the gesture. A key with a popup doesn't repeat. A physical
keyboard key with a one-shot modifier sends one complete chord per press;
holding it won't accidentally type unmodified repeated characters.

A macro sends keys in order, each with the modifiers named before it:
`CTRL f d` is Ctrl+F, then D. An escaped `\n` in a macro sends Enter
(for example, `":wq\n"` sends the Vim save-and-quit command).
The named Termux keys BACKSLASH, QUOTE and APOSTROPHE produce their characters.
For reverse tab use BACKTAB (also BTAB, SHIFTTAB, or ISO_LEFT_TAB), a
"SHIFT TAB" macro, or the "ESC [ Z" macro; these send native Shift+Tab
rather than typing an escape sequence. Quoted \033[Z, \e[Z, and \u001b[Z
spellings are supported too, including double-backslash forms. Unrecognized
backslash escapes are preserved, not silently stripped. Up to three rows of
ten; '[]' hides the bar. Termux's own
actions (KEYBOARD, DRAWER) aren't keys here, and what can't be read shows in
the banner on home while the last good layout stays.

This phone build keeps its settings on a [Feather](https://github.com/t1nk333r/feather)
server (its device backups, plan 088): settings › backup. Paste a token of
kind *device backups only*, limited to `dev.omalauncher`; then back up now or
daily on Wi-Fi, and restore any of this launcher's backups there: this phone's,
an earlier install's or another phone's. A backup holds home and its pages,
widgets and their saved values, the dock, drawer groups, hidden apps, app names
and icons, gestures, style, and your own themes and backgrounds. It never holds
Linux, a widget's secrets or Android widget IDs: enter secrets and add Android
widgets again after a restore. A restore backs the phone up first, then
restarts the launcher and puts the backup in place as it starts.

This phone build also lets a coding agent on your computer make widgets and apps:
settings › pc agent. Turned on, the launcher serves MCP on port 8765, behind a token, to
the phone itself, private networks (your Wi-Fi, or any other one the phone joins: a
café's too, so the token matters) and Tailscale; not to mobile data. Android may hold
its connections while the screen is off. Tap an address there to copy the command that
adds the phone to Claude Code:

```sh
 claude mcp add --scope user --transport http omalauncher http://<phone>:8765/mcp --header "Authorization: Bearer <token>"
```

(The leading space keeps the token out of the shell's history: fish, bash with
`ignorespace`, zsh with `hist_ignore_space`. "other agents" copies the same as MCP JSON
config.) The agent can list and read the files in the widgets folder (your widgets' too,
and the docs), write and delete `.owl` files there, and check one: the launcher loads it
and sends back its errors and pictures of it with live data, as `owl-check` does in
Linux. Overwritten and deleted files are kept in the folder's `.pc-agent-history`.

Until you allow commands there, a widget from the computer may only show things, keep its
own values and use servers on the internet: one that would run Linux commands, read files,
notifications or your apps, act as you (open apps or links, copy, notify, reply, type), or
reach the phone itself or your home network is refused, since it could show what's in
Linux, your coding agents' keys too. Then the agent checks only the files it wrote, and one
it puts in place of yours starts without your widget's saved values (they're set aside in
the launcher's own files), since its pictures would show them. `drawer.owl` and
`keybar.owl` act as you, so editing them needs commands allowed.

## Building

```sh
./scripts/fetch-proot.sh          # Termux's proot, built with patches/proot -> app/src/main/jniLibs (needs bsdtar, python3)
JAVA_HOME=<JDK 17> ./scripts/fetch-sherpa.sh  # sherpa-onnx, voice's speech recognition -> app/libs (needs unzip)
./gradlew :app:installFossDebug
# optional: skip the 830 MB download on the device
adb push ArchLinuxARM-aarch64-latest.tar.gz ArchLinuxARM-aarch64-latest.tar.gz.sig /sdcard/Android/data/dev.omalauncher/files/
```

Linux images are downloaded over HTTPS and verified against Arch Linux ARM's pinned signing key before extraction. An ADB-supplied image also needs its matching `.tar.gz.sig`. Existing Linux installations are unchanged. See [Linux download verification](docs/LINUX_DOWNLOAD_VERIFICATION.md).

Tests: `./gradlew $(scripts/affected-tests.py)` runs the unit tests a change can
affect, from where the branch left its upstream to the working tree (`--base <ref>`
starts elsewhere; it prints what it picked and why). It runs none when nothing they
use changed, and all of them when a build file did. `./gradlew :owl:test
:app:testFossDebugUnitTest` runs every test. `./gradlew :owl:owlJar`
builds `owl/build/cli/owl.jar`, the checker the widget store's CI runs.

Window recovery has Android device tests:
`./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=dev.omalauncher.WindowRecoveryTest`.
Use a disposable development install/device, not an install holding live work.

In debug builds you can launch guest commands with
`adb shell am start -n dev.omalauncher/.MainActivity --es exec foot`.

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): the compositor, rendering, GPU
  acceleration, and how updates reach existing installs
- [docs/RELEASING.md](docs/RELEASING.md): Play releases and store assets
- [app/src/main/assets/widgets/README.md](app/src/main/assets/widgets/README.md):
  the widget language
- [AGENTS.md](AGENTS.md): working on the code, as a person or a coding agent:
  build and test, the rules for changes, commit style

## Layout

- `app/`: the Android app (Kotlin, Jetpack Compose, and the JNI bridge in `src/main/cpp`)
- `owl/`: the widget language and the `owl` command line, plain Kotlin
- `art/`: SVG masters for the app, agent and store icons
- `store/`: Play listing sources (screenshot frames, privacy policy)
- `fastlane/`: the Play listing and the upload lanes
- `scripts/`: fetching proot and theme colors, rendering icons, screenshots and widget previews

## License

MIT, see [LICENSE](LICENSE), for Omalauncher's own code and artwork. The
coding agents' logos, the symbol font and Omarchy's theme colors are not
covered; [THIRD_PARTY.md](THIRD_PARTY.md) lists them with their sources and
licenses. The app also ships proot (GPL-2.0, built from Termux's source with
`patches/proot`), talloc and libandroid-shmem (LGPL-3.0 and BSD-3-Clause,
built from source the way Termux builds them) and libghostty-vt (MIT) with what it builds in, listed in
the app under settings › licenses.

Omalauncher is an independent project and is not affiliated with or endorsed
by Omarchy, Arch Linux, or the makers of the coding agents it installs.
