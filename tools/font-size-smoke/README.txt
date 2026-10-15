LUS 0.8.3 native font-size regression fixture

Run from the repository root on Windows with Java 25:
  gradlew.bat -I tools/font-size-smoke/smoke.init.gradle runClient

The fixture uses the packaged runtime JAR, not the main development classes.
It creates an isolated run directory at work/font-size-0.8.3+26.1.2/run,
and a disposable singleplayer world. It never opens a user world or connects
to Hypixel. SimSun (宋体) and Consolas system fonts are needed for reference
checks; these font files are not distributed with LUS.

To verify the reported mod combination, place Devonian 1.34.9 and its Fabric
Language Kotlin / Hypixel Mod API dependencies in the isolated mods directory.
Run once without Devonian and once with it. Do not install the smoke fixture
in the user's normal game. A test stops its own isolated client on completion.

Checks include: actual baked glyph geometry and advances, shaped mixed-script
widths, combining marks, symbols and Emoji, world text vertex output, cache
reuse, 50/100/150/200 percent and asymmetric script sizes, default-font scaling,
failed font selection preserving prior settings, actual slider/apply/reset
buttons, 1 percent keyboard increments, saved reload, Unicode, GUI resize,
resource reload, Chinese search aliases, chat wrapping/clickable glyphs/link
actions/input selection/scroll bounds, native item tooltips and HUD sizing.

Success marker: LUS_V083_COMPLETE devonian=true/false.
Failure marker: LUS_V083_FAILED. A Gradle exit code alone is not sufficient.
Screenshots appear in ../screenshots-v083-devonian or -standalone relative
to the test run directory. The fixture is excluded from the runtime mod JAR.
