Font compatibility regression fixture (not included in the runtime mod).

Requires Java 25, Minecraft assets and Windows fonts SimSun / STKaiti / Consolas.
The test uses their localized names (宋体 / 华文楷体).

Run from project root:
  gradlew.bat -I tools/font-compat-smoke/smoke.init.gradle runClient

To reproduce the reported mod combination, place Devonian 1.34.9 and its
Fabric Language Kotlin / Hypixel Mod API dependencies into
work/font-compat-<project-version>/run/mods before running.
Do not use a normal gameplay directory: the fixture changes its test config.
The LUS runtime JAR is staged automatically; developer classes and font-library
dependencies are excluded from the launch classpath to test the bundled JAR.

Pass requires LUS_FONT_COMPAT_COMPLETE in the log. A successful Gradle exit
alone does not prove a pass. The fixture verifies actual baked glyphs for
Chinese / Latin / numbers in both default and Unicode font sets, switching,
saved config reload, resource reload, icon fallback and 1000 cache hits.
Screenshots show native GUI text and a native tooltip with Devonian active.
