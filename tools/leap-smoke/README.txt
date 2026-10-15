LUS 0.8.4 manual Leap native fixture (Java 25 / Minecraft 26.1.2)

Run: gradlew.bat -I tools/leap-smoke/smoke.init.gradle runClient
With cached assets, offline: append --offline -x downloadAssets

Loads the production JAR into work/leap-0.8.4+26.1.2/run with a disposable
offline world. No user instance, user world or Hypixel connection is used.
An interaction spy replaces the fixture's game mode and captures item-use and
container clicks, so the synthetic menus never send interaction packets.
Input is delivered through the actual KeyboardHandler and MouseHandler mixins.

Checks: manual menu preconditions, no queued early key, chat/tick inactivity,
exact vs partial usernames, repeated/held keys, unloaded menu, duplicate heads,
carried items, side-button bindings, held-Leap left click, pending contents,
menu close, mode switch, timeout, reset and disabled feature.
The menu selection and real UI rendering are tested; server teleport acceptance,
live Hypixel tab/sidebar format and third-party Leap menu replacements are not.

Required success marker: LUS_LEAP_SMOKE_COMPLETE.
Failure marker: LUS_LEAP_SMOKE_FAILED. Gradle exit code alone is insufficient.
Screenshots and result.txt are in ../screenshots relative to the run directory.
The smoke classes are excluded from production artifacts.
