# References and artwork

- Hypixel SkyBlock Wiki: https://hypixelskyblock.minecraft.wiki/ (community reference,
  CC BY-NC-SA 3.0, with additional site terms). User-designated game knowledge source.
  Local corpus, provenance, scope, search and update instructions:
  `knowledge/hypixel-skyblock-wiki/README.md`. Downloaded Wiki content remains separate
  from project source licensing and is not included in the mod JAR.

- Skyblocker: https://github.com/SkyblockerMod/Skyblocker (LGPL-3.0).
  Inspected StatusBarTracker.java, SkyBlockIcons.java and fancybars/FancyStatusBars.java
  to understand public Actionbar glyphs, resource values, absorption estimation, defense reduction and experience data.
  This mod contains an independently implemented parser and HUD. No Skyblocker
  source files or artwork are redistributed by that HUD implementation, and Skyblocker is not a dependency.
  Version 0.9.0 separately adapts the four corpse helmet IDs/colours through
  SkyDiao; its LGPL provenance is recorded in THIRD_PARTY_NOTICES.md.
  Equipment/pet HUD observations additionally adapt SkyBlockEquipmentUpdater,
  PetCache, SkyblockInventoryScreen and PetWidget at fixed source commit
  64fd061b9eee19cdd2392d3baf96ef780acc6435 (v6.10.4+26.1.2). Only server-observed
  menus, current-pet tab/chat signals and complete item components are cached;
  missing equipment/pet data is not invented. Source and licence scope are in
  THIRD_PARTY_NOTICES.md. Equipment categories: Wiki Equipment revision 854712
  (2026-10-08), https://hypixelskyblock.minecraft.wiki/?oldid=854712; Pets menu:
  Pets revision 857502 (2026-10-13), https://hypixelskyblock.minecraft.wiki/?oldid=857502.
- Pet Growth HUD numeric XP costs and rarity offsets use NotEnoughUpdates-REPO
  constants/pets.json (MIT, Copyright (c) 2020 Moulberry), inspected 2026-10-17:
  https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO/blob/master/constants/pets.json
  Licence: licenses/NotEnoughUpdates-REPO-MIT.txt. The independent PetProgress
  implementation embeds the small numeric ladder; it does not download a repository
  or depend on NEU. Cross-checks: Wiki Module:Pet/LevelingData revision 853914,
  https://hypixelskyblock.minecraft.wiki/?oldid=853914; Bingo Pet revision 855324,
  https://hypixelskyblock.minecraft.wiki/?oldid=855324; Golden Dragon Pet revision
  851595, https://hypixelskyblock.minecraft.wiki/?oldid=851595. PetTabProgress checks
  the Pet widget's displayed level and XP against a confirmed cached pet. Tab text
  formats were checked against NEU PetInfoOverlay (protocol reference only; no code port):
  https://github.com/NotEnoughUpdates/NotEnoughUpdates/blob/master/src/main/java/io/github/moulberry/notenoughupdates/miscfeatures/PetInfoOverlay.java
  Tab values retain their displayed precision; otherwise the HUD labels its Pets
  menu XP snapshot. Skill XP is not extrapolated into pet XP. Wiki content is not bundled.
- Fabric example project and API documentation: https://github.com/FabricMC/fabric-example-mod/tree/26.1.2
  and https://github.com/FabricMC/fabric-api/tree/26.1.2.
  Gradle wrapper bootstrap files originate from the Fabric example project.
- Diablo IV inspired the paired resource-vessel composition. Version 0.6.0 uses newly generated ornate frame sprites, based on the user's visual references, plus independently coded dynamic liquids and layout.
  No extracted Blizzard textures, logos or game assets are included. This is an unofficial fan mod.
- Additional configuration UI references requested by the user (read for structure,
  not copied or bundled):
  - NoammAddons (CC0-1.0), commit 4164abc38500e041a805e03ca0f01b46e37bd8a5:
    https://github.com/Noamm9/NoammAddons/blob/4164abc38500e041a805e03ca0f01b46e37bd8a5/src/main/kotlin/com/github/noamm9/ui/clickgui/components/FeatureConfigWindow.kt
    Feature/settings separation, toggle and dropdown persistence.
  - Odin (BSD-3-Clause), commit b0058000511ef755dfc6379330a1d23404e08df2:
    https://github.com/odtheking/Odin/blob/b0058000511ef755dfc6379330a1d23404e08df2/src/main/kotlin/com/odtheking/odin/clickgui/ui/ModuleView.kt
    Module entry and per-module settings organization.
  - Devonian (GPL-3.0), commit 1eee3a10c5bbde5acf92d15127605a408b7dd009:
    https://github.com/Synnerz/devonian/blob/1eee3a10c5bbde5acf92d15127605a408b7dd009/src/main/kotlin/com/github/synnerz/devonian/config/ui/talium/ConfigGui.kt
    Screen navigation and scrollable configuration categories. Version 0.5.0 uses an independently
    written sidebar, global bilingual option search, charcoal/lavender palette and flat controls.
    No Devonian source or visual assets are copied.
  Our UI is independently written with Minecraft's native Screen, Button,
  ContainerObjectSelectionList and AbstractSliderButton. No third-party UI library
  is required. These referenced mods are not dependencies.
- Custom ESP (0.4.0) additionally references NoammAddons at the same commit:
  - `features/impl/dungeon/StarMobESP.kt`: handling separate armor-stand name tags
    and resolving nearby mob entities.
  - `features/impl/dev/Box3D.kt`: loaded-entity iteration and bounding-box highlights.
  - `utils/render/world/Render3D.kt`, `RenderBatcher.kt`, `NoammRenderPipelines.kt`:
    interpolated camera-relative boxes, camera-forward tracers, batched lines,
    per-vertex line widths and depth/no-depth pipelines.
  Implementation uses Fabric and Minecraft APIs directly, without UniversalCraft,
  Kotlin or a NoammAddons runtime dependency. Expression trees and rule editors are new.
- Scratch inspired the condition editor's block palette, nesting and drag-to-container interaction.
  The blocks are independent code-native Minecraft widgets, with no Scratch code or assets bundled.
- The four 0.6.0 themes use five image-generated RGBA source frames, archived in
  assets/sanctuary_orbs/textures/hud/sculpted/. Prompts and provenance are in ARTWORK.md.
  Silver Lace follows the user-supplied silver lace / charcoal / cool-blue reference.
  BakeHudArt creates code-native liquid/glass materials; HdHudArt composites these
  with normalized frame sprites into HudFrameCache.

- Manual Quick Leap (0.8.4): Quoi AutoLeap, Floor7, Dungeon and LeapManager,
  GPL-3.0, commit 51c1eb006ff33ce537d9e1a227afa65779af5cb3:
  https://github.com/jcnlk/quoi/blob/51c1eb006ff33ce537d9e1a227afa65779af5cb3/src/main/kotlin/quoi/module/impl/floor7/AutoLeap.kt
  https://github.com/jcnlk/quoi/blob/51c1eb006ff33ce537d9e1a227afa65779af5cb3/src/main/kotlin/quoi/api/skyblock/dungeon/Floor7.kt
  Position-based manual selection ported to Java; all automatic triggers removed.
  Item/menu reference from the local wiki snapshot generated 2026-10-13 UTC:
  Spirit Leap, revision 849721 (2026-10-01), https://hypixelskyblock.minecraft.wiki/?oldid=849721;
  InfiniLeap, revision 855029 (2026-10-09), https://hypixelskyblock.minecraft.wiki/?oldid=855029.
  Both use the Spirit Leap player-head menu. Cooldowns remain server-controlled;
  the 250 ms local press debounce is not an item cooldown implementation.

Offline previews export the same cached artwork used in the mod; their background,
inventory contents and font are illustrative. Separately labeled native smoke screenshots
show Minecraft rendering with demo values, not a connected Hypixel gameplay scene.

- Item list (native NEU port, 0.9.13 local): NotEnoughUpdates, LGPL-3.0-or-later,
  https://github.com/NotEnoughUpdates/NotEnoughUpdates (NEUOverlay, NEUManager,
  GuiItemRecipe, RecipeType, RecipeHistory, APIManager, ItemPriceInformation,
  AhBzKeybind, Itemlist). Replaces the earlier optional REI adapter with a
  standalone native MC 26.3 sliding Item List, 7-type recipe/usage viewer
  (Crafting, Forge, NPC Shop, Kat, Trade, Mob Loot, Essence Upgrades), left-side
  in-game InfoPane + browser Wiki, and optional keyless Moulberry Lowest BIN +
  Hypixel v2 Bazaar price sync. Legacy NBT/item conversion retains Skyblocker
  6.10.4+26.1.2 (64fd061b9eee19cdd2392d3baf96ef780acc6435, LGPL-3.0-or-later)
  adaptations (NeuItemBuilder, ItemIdentity, LegacyStringNbtReader).
  Runtime data is read from MIT NEU-REPO JSON (items/, itemsOverlay/4903/,
  constants/parents.json, constants/petnums.json, constants/essencecosts.json).
- Chat history: sqlite-jdbc 3.53.4.0,
  https://github.com/xerial/sqlite-jdbc/releases/tag/3.53.4.0;
  FTS5 trigram behavior https://www.sqlite.org/fts5.html#the_trigram_tokenizer.
  Shorter-than-three-codepoint queries use literal matching instead of MATCH.

- Screen improvements (0.7.0) adapt Better Screens (GPL-3.0), commit
  3c6f994162b2075be2130dea96dea01075c9b878:
  https://codeberg.org/MicrocontrollersDev/Better-Screens
  Cursor logic originates in Firmament (GPL-3.0-or-later), screen protection in
  MoulberrysTweaks (MIT). Ported to Minecraft 26.1.2 and native LUS settings.
  Full attribution, changes and license terms are in THIRD_PARTY_NOTICES.md.
  The combined release is GPL-3.0-only and includes corresponding source.

- Rounded settings renderer (0.8.0): NVGRenderer, Unlicense, commit
  f4e8272a83964a3760e6d8a739c70e8274cc14b7, https://github.com/Noamm9/NVGRenderer.
  Java adaptation, state restoration, cached PiP texture and native widgets.
- Standalone text engine (0.8.0): ModernUI-MC, LGPL-3.0-or-later, commit
  4724428a0be612accbc596025e2620ab3e6522fb, https://github.com/BloCamLimb/ModernUI-MC.
  Ported font module and shaders; Modern UI Core 3.13.0 / Arc3D 2026.2.0 libraries
  embedded. Full attribution and changes: THIRD_PARTY_NOTICES.md.

- ClickGUI 0.8.6: independently implemented collapsible setting columns plus a separate Noamm-style category view with draggable/resizable feature windows, per-window scrolling and global search, visually informed by NoammAddons FeatureConfigWindow at commit 4164abc38500e041a805e03ca0f01b46e37bd8a5 (link above). No Kotlin source was copied.
# LUS 0.9.11 container and experiment references

- Local 0.9.12 AutoClicker scheduling/whitelist revision: Starred AutoClicker tag `0.0.2`, release commit `246a76d`, BSD-3-Clause, Copyright (c) 2026 Starred. https://github.com/skies-starred/AutoClicker/tree/0.0.2 . Inspected `AutoClicker.kt`, `utils/ItemUtils.kt`, `config/AutoClickerConfig.kt` and LICENSE as source only. Adapted the per-tick CPS credit principle and UUID → SkyBlock ID → name priority; LUS retains its own input injection, configuration and GUI. No jitter, commands, custom triggers or mining helpers imported. License: `licenses/AutoClicker-0.0.2-BSD-3-Clause.txt`.

- NoammAddons, CC0-1.0, commit `26f11d3b695aa11b4737bb8dc1f9b07241cd52a0`: Storage, Inventory Search and TermAutoClicker. https://github.com/Noamm9/NoammAddons/tree/26f11d3b695aa11b4737bb8dc1f9b07241cd52a0
- OdinClient 0.3.6-r2, BSD-3-Clause, commit `4df18c564c097ae630ef0eb2aa1f42837e62fdcf`: https://github.com/skies-starred/OdinClient/blob/0.3.6-r2/src/main/kotlin/foo/starred/odinclient/features/impl/general/AutoExperiments.kt
- SkyDiao, MIT, commit `7a0776fb219f200852f15da0d6796b8ca574e02e`: restored previously ported AutoFish signals and timing, without large-sea-creature reporting.
- Local Wiki corpus snapshot: 2026-10-13. Experiments revision 847282 (2026-09-28): https://hypixelskyblock.minecraft.wiki/?oldid=847282
- Metaphysical Serum revision 833515 (2026-09-06): https://hypixelskyblock.minecraft.wiki/?oldid=833515
- Experimentation Table/UI revision 767735. Wiki descriptions establish game concepts, not proof of the current server's packet ordering or menu labels. Native fixtures in this change are synthetic. Live phase transitions and Superpairs special effects still require passive manual captures.

Greenhouse: see GREENHOUSE.md for pinned SkyShards/Skyblocker/Litematica sources,
Wiki revision boundaries, deployment details and native/browser validation.

- Xalx locator (2026-11-21): Wiki Xalx revision 834430, local corpus snapshot
  2026-10-13; https://hypixelskyblock.minecraft.wiki/?oldid=834430 . Current page
  https://hypixelskyblock.minecraft.wiki/w/Xalx checked for its Crystal Hollows /
  Goblin Holdout location. No verified block template was found. LUS independently
  observes exact Xalx / [NPC] Xalx loaded armor-stand nameplates, in Crystal Hollows
  only; retains the observed position until disabled or the lobby/world changes.
  Nameplate coordinates are not adjusted using an invented NPC/structure offset.
  Actual live-server nameplate representation remains unverified.

- Wolf Slayer Helper: SkyPocket (`FriedLoop/Skypocket-for-hypixel-skyblock`),
  commit `e58cae9993181a285aebe2c91b1e122d0eab499f`, Copyright (C) 2026 bitveil,
  LGPL-3.0-or-later (`licenses/SkyPocket-LGPL-3.0.txt`). Adapted T1-T5 Wolf boss
  recognition, T5 Packmaster Soul summon coat/riding detection, render-only summon
  hiding, floating world marker, and local boss radar logic into LUS; uses original
  procedural textures and adds strict unique-candidate summon resolution plus an
  optional own-boss-only T5 marker toggle. Full attribution in THIRD_PARTY_NOTICES.md.

- Item List official SkyBlock textures: Noamm9/PackDisabler (CC0-1.0, https://github.com/Noamm9/PackDisabler).
  `hypixel-item-models.json` extracts only the `hypixelModel` entries from PackDisabler's `skyblock-items.json`,
  and `HypixelItemModels` aligns ID normalization (`:` -> `-`) and `skin` -> `id` precedence while respecting
  PackDisabler's whitelist and replacements at render time. Full notice in THIRD_PARTY_NOTICES.md.


- Shard Fusion Optimizer API: Campionnn/SkyShards (MIT, Copyright (c) 2026 Campion,
  https://github.com/Campionnn/SkyShards, commit `dee7f05909cc1438b4899408fd5e6c024c192701`).
  Bundled gzipped `public/fusion-data.json` at
  `src/main/resources/assets/sanctuary_orbs/data/shard-fusion-data.json.gz`; pure-Java port of
  `fusionMath.ts`, `minCostSolver.ts`, and `recipeTree.ts` in `dev.sanctuaryorbs.shards`.
  Full notice: `licenses/SkyShards-MIT.txt` and `THIRD_PARTY_NOTICES.md`. No Wiki corpus data is bundled.