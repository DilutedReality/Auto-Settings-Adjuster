<p align="center"><img src="docs/logo.png" width="160" alt=""></p>

# Auto Settings Adjuster

**Video settings picked for your PC, then tuned while you play.**

Minecraft starts every PC on the same video settings, and in a modded game many of the costly settings sit in other mods' config files. On a weak PC the game stutters, and on a strong one it looks plainer than it has to. This mod reads your graphics card, video memory, screen, processor and memory and sets render distance, simulation distance, graphics, particles, clouds, entity distance and biome blend to match. Then it measures your frame rate in game and changes one setting at a time until the game runs smoothly.

Works on its own, with or without other mods. When popular mods such as Sodium, Distant Horizons, Particle Rain or Create are installed, it tunes their costly settings too.

## When you start the game
- **Auto picks each setting.** Your graphics card, video memory, screen, processor and memory decide every setting. Auto is the default preset.
- **Six presets.** Pause > ⚙ Presets has Auto, Viking, Low, Medium, High and Ultra. Viking goes lowest, for laptops with built-in graphics.
- **Shaders, with Iris.** On its first start Auto turns shaders off, even if they were on; press K to turn them on whenever you like. While they are on, Auto moves between MakeUp - Ultra Fast, Complementary Reimagined and Complementary Unbound when you have them (their Euphoria Patches versions too). It starts on the lightest and moves to a heavier one only if your PC has room. Pick a pack yourself in Iris' menu and Auto keeps it and leaves the shader switch alone. Other packs are left alone too, except BSL: Auto replaces it with one of these, unless you picked it after Auto's first start. The High and Ultra presets turn shaders on and switch to their own pack if you have it (High: Complementary Reimagined or BSL; Ultra: Complementary Unbound or Reimagined), even if you picked another. Viking, Low and Medium turn shaders off.
- **Memory advice.** If Minecraft has much less memory than its mods need while your PC has plenty to spare, or more than 16 GB, a message at start says how much to set in your launcher. Auto never changes the launcher's memory itself.

## While you play
- **It adjusts step by step.** About a minute after you start playing, Auto measures the game. Below about 100 FPS (a goal of 90 with a safety margin) or with stutter, it lowers one setting and measures again. If your PC has plenty of room, it raises settings first, one at a time and at most three times per start. If VSync or an FPS cap holds the game lower, that cap becomes the goal instead. Once the game runs well, or after lowering a setting that needs a restart, Auto rests until the next start.
- **Only when it doesn't get in the way.** Auto changes things only while you are in a menu or standing still. After 10 minutes of play it stops and keeps what it found. Only the shader pack can still change after that, unless you picked it yourself.
- **Limits outside the game.** A limit set outside the game, such as a laptop's battery saver or a driver frame limit, holds the frame rate at a round number. Auto recognises it and leaves your settings alone instead of making the game plainer for nothing.
- **Video settings you change are left alone.** Change render distance, simulation distance, graphics, particles, clouds, entity distance or biome blend yourself, or pick a shader pack, and Auto stops touching it. A video setting you changed gets a gold border in Video Settings (the game's own screen, Sodium's and Reese's Sodium Options'). Pause > ⚙ Presets can hand it, or the shader pack, back to Auto.
- **Other mods' settings.** A value you set in another mod's own menu counts as that mod's highest level from the next start: Auto keeps it on the top level and works out the lower levels from it. To keep one setting exactly as you set it on every level, add a `skip:` line to `config/auto_settings_adjuster/rules.txt`.
- **Far terrain.** Distant Horizons' distance, detail and threads (and the threads of Turbo for Distant Horizons) are picked for your PC, like the render distance. Set one yourself in that mod's menu and Auto leaves it alone from then on. From the next start it is listed in Pause > ⚙ Presets, where you can hand it back. Choosing Viking, Low, Medium, High or Ultra sets it again; Auto keeps yours.
- **Clouds, with Distant Horizons.** Distant Horizons turns the game's own clouds off by itself, as they would be drawn over its far terrain. Auto leaves that alone and sets the clouds of Distant Horizons and other mods instead.
- **After a modpack update.** An update can replace the game's `options.txt`, Distant Horizons' settings and Iris' settings with Minecraft's defaults or the pack's own. Auto then puts back the video settings it looks after, with the values you set yourself, and your shader pack. It does not restore other options, such as VSync, GUI scale and keys.

## Never so low that it looks broken
- Mobs never vanish close to you, far terrain never cuts into nearby chunks, and effects never turn into blocks. Only the Viking preset goes lower than that.
- Auto never hides blocks, mobs or items near you (on the lower levels a few mods draw small item details, such as items in frames or inside machines, over a shorter distance), never makes sounds silent, and never turns off something you need to play, such as the particles that show Create: Atmospherics' updrafts for gliders.

## Mods it also tunes
When one of these is installed, Auto tunes its costly settings to the same level as the rest. None of them is needed.

- **Renderers:** Sodium, Embeddium
- **Distant terrain:** Distant Horizons, Turbo for Distant Horizons
- **Clouds:** Simple Clouds, Better Clouds, Create: Atmospherics, Distant Horizons, Dynamic Surroundings, Sodium Extra, Embeddium Extra
- **Weather particles:** Particle Rain, Weather2, Weatherglass, Visuality, Create: Atmospherics, Simple Clouds, Dynamic Surroundings
- **Dynamic lights:** LambDynamicLights, Sodium Dynamic Lights, TaCZ gun lights
- **Model detail:** Entity Model Features, Entity Texture Features, 3D Skin Layers, Lodestone
- **Sound:** Sound Physics Remastered, Dynamic Surroundings
- **Sea:** Create: Atmospherics, Sable Waves
- **Extra effects:** Particle Core, Subtle Effects, Particular, Falling Leaves, Dynamic Surroundings, Physics Mod, Create, Flywheel, Create Big Cannons, Create: Deep Seas, Crush Depth, Steam 'n' Rails, Loconautics, Create Propulsion, Timeless and Classics Zero, TaCZ Tactical Breaching, Mekanism, Applied Energistics 2, Advanced AE, PneumaticCraft, Tinkers' Construct, Alex's Caves, Mowzie's Mobs, Quark, Supplementaries, Amendments, Better Combat, More Culling, Tide, What Are They Up To, Zombie Awareness, Coasters Immersion

### How it handles other mods
- **Only settings that cost frame rate.** Auto changes particle counts, effect distances, and the detail of far terrain, clouds, lights, models, sound and sea. On the lower levels it also turns some effects off. On a weak processor, or on Viking, that can include Sound Physics' echo and muffling.
- **Two mods doing the same job.** When two mods both draw clouds, for example, Auto sets both to the same level, so whichever one you see is tuned. If a mod's own switch for something is off (say, Create: Atmospherics' custom clouds), Auto leaves that mod's settings for it alone.
- **Each mod's own limits.** Auto reads the limits a mod writes in its config ("Range" and "Allowed Values") and stays inside them.
- **The modpack's own values.** The settings a modpack ships with count as the pack's own. On the highest level Auto writes them back. Below that it never goes past them, and an effect the pack switched off stays off. The few exceptions are under "The pack's own values" below.
- **Only settings that exist.** Auto never adds a setting a mod doesn't have, and if a setting appears twice in a file, Auto leaves it alone.

## For modpack makers
Auto keeps its files in `config/auto_settings_adjuster/`. Ship that folder with your pack. Three of them are for you; the fourth, `this-game.txt`, is Auto's own note of what it wrote, and it does no harm in a pack.

- **`what-auto-changes.txt`** lists the settings of other mods that Auto changes in this game, with their value on each level (some show "picked for this PC" or a percentage instead), so you can see what Auto does in your pack. The game's own video settings and Iris' shaders are not in it. Auto rewrites it at every launch, so editing it does nothing.
- **`pack-values.txt`** holds the pack's own value of each setting. Auto fills it in by itself.
- **`rules.txt`** holds your rules. The first time, Auto writes it with examples. Every example starts with `#`, so none of them is active until you remove the `#`.

Don't ship `auto_settings_adjuster.txt` and `auto_settings_adjuster-shaders.txt` from the game folder. Those hold each player's own state.

### The pack's own values
Auto works these out by itself. Set each mod's config the way your pack should look on a strong PC. The first time Auto sees a setting, it takes that value as the pack's own. If you change a setting later, in the file or in the mod's menu, Auto notices at the next launch and takes the new value instead. Auto writes the other mods' settings again at every launch, so a pack update or a newly added mod counts from the next launch on.

Two kinds of value need your help:
- **A number Auto uses on a lower level**, often half of the mod's default. The first time, it looks like Auto's own write, and Auto uses the mod's default instead. `pack-values.txt` then shows `?` as the pack's own value: write your number there in its place.
- **A mode Auto has no level for**, such as `NONE` for Distant Horizons' `vanillaFadeMode` or Create: Deep Seas' `waterStyle`. Below the highest level Auto writes one of its own modes there. Add a `skip:` line to keep yours.

There is another case Auto can't tell apart. If your new value is one Auto itself wrote earlier in the same session (for example because you tried several presets), it looks like Auto's own write, and Auto changes it back at the next start. To make it stay, choose **Ultra**, restart the game and set it once more.

Before you copy your config folder into the pack, choose **Ultra** in Pause > ⚙ Presets. On Ultra almost every setting holds the pack's own value again. A few are always picked per PC, such as Distant Horizons' distance and threads and Sound Physics' ray counts, and Auto sets those on each player's PC anyway.

### rules.txt
One rule per line. The file is the mod's config file name inside `config/`, subfolders included (like `visuality/config.toml`). The setting is its name with sections joined by dots, the way `what-auto-changes.txt` shows it. Changes take effect at the next launch. (On a player's very first launch Auto tunes everything once it has looked at the PC, and some mods only read their settings at start, so a few changes only show after one restart.)

```
# Never change one mod (its mod id):
skip: tacz

# Never change one setting (it keeps the value it has now, so set yours first):
skip: createbigcannons-client.toml | client.bigCannonBlast.showExtraSmoke

# Your own values for the four levels light, reduced, high, full ("pack" = the pack's own value):
values: particle_core_config.toml | maxParticlesPerSheet | 2048, 4096, 8192, pack

# The same for a mod Auto does not know. It follows the effects level unless you name another kind:
values: mymod-client.toml | rendering.particleCount | 10, 20, 40, pack
values: mymod-client.toml | rendering.cloudQuality | LOW, MEDIUM, HIGH, pack | clouds

# Only these mods' settings for one kind of thing (the other mods' settings for it stay as they are):
in-charge: clouds | simpleclouds

# Ignore the pack's own values and use Auto's own values instead:
pack-values: ignore
```

The kinds are `leaves`, `terrain`, `clouds`, `weather`, `lights`, `models`, `effects`, `sound` and `sea`. Files must be inside `config/` and end in `.toml`, `.json`, `.json5` or `.properties`; a line naming any other file is left alone. A line Auto doesn't understand is named in the game log, and the other lines still work.

### The levels
Each kind of setting has four levels: light, reduced, high and full. Full is the pack's own value. Roughly, Viking and Low use light, Medium uses reduced, High uses high and Ultra uses full. Some kinds skip levels: clouds, terrain and lights go from reduced straight to full, leaves use only light and full, and sea never uses light. Auto picks each kind separately for each PC, so a PC with a strong graphics card and a weak processor can get full clouds and reduced sound.

## Known limits
- **Embeddium, and old Sodium versions such as 0.6:** their Video Settings screen shows no gold border on settings you changed yourself. Auto still leaves them alone.
- **Restart for some changes:** some mods read their settings only when the game starts. What Auto or a preset changes in them while the game is running, the very first launch included, shows after a restart.
- **On a server** the server decides the simulation distance and how busy the world is. Auto only changes what your own PC draws.
- **Shader packs** are picked with Iris only.
- **Mods Auto doesn't know** are left as they are. A modpack can add them with `rules.txt`.

## Requirements
- Minecraft 1.21.1 with NeoForge 21.1 or newer.
- Nothing else. Every other mod is optional: Auto only changes mods that are installed, and only the settings it lists in `what-auto-changes.txt`, plus Iris' shader pack and shader switch.
- For shader packs: Iris.
- Client only: it does nothing on a server, and players don't need it to join.

## Tested with
Minecraft 1.21.1. Version 1.0.2, in a build from shortly before its last fixes, on NeoForge 21.1.268 in the Brass & Arcana modpack (about 210 mods, among them Sodium 0.8.15, Iris 1.8.14 Beta 1, Distant Horizons 3.5.0, Create and Create: Atmospherics).

Version 1.0.0 on NeoForge 21.1.265: with no other mods; with Embeddium 1.0.15 and Embeddium Extra; with Sodium 0.8.15, Reese's Sodium Options, Iris 1.8.14 Beta 1, Physics Mod, Simple Clouds, Better Clouds, Particle Rain, Weather2, Subtle Effects, 3D Skin Layers and Sodium Dynamic Lights; with Sodium 0.8.15, Sodium Extra 0.9.7, Dynamic Surroundings 0.4.9, Particular 1.6.3, Falling Leaves 2.6.0 and Entity Texture Features 7.2.10; and in a modpack with 214 mods, among them Sodium 0.8.13, Iris, Distant Horizons, Create and Create: Atmospherics.

Its settings for other mods were also checked outside the game on copies of real config files from two modpacks and from test games: every supported mod at once and none, each through every preset, and 300 random mixes of mods.

## Credits
Made for the Brass & Arcana modpack and shared so everyone can use it. MIT licence.

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.

## Pictures
The preset screen (Pause > ⚙ Presets): what the current preset sets, which installed mods it tunes, and what Auto found on this PC.

![](docs/screenshots/1-presets.jpg)

Each preset at the same spot in a modpack with 214 mods (1920 x 1080, RTX 4080 SUPER): Viking 1,088 FPS, Low 972, Medium 934, High 320 with Complementary Reimagined, Ultra 237 with Complementary Unbound.

![](docs/screenshots/2-presets-fps.jpg)

## Bug reports
Please report problems in the [issues](https://github.com/DilutedReality/Auto-Settings-Adjuster/issues): say which preset and which mods, and add your `latest.log`. If it is about another mod, add your `config/auto_settings_adjuster/what-auto-changes.txt` too.

## The source
The mod's code is in `src/main/java/gg/autosettings`:
- `HardwareTiers`, `SmartTune`: read the PC (graphics card, video memory, screen, processor, memory) and pick each setting.
- `FpsTuner`, `TuneLadder`: measure the frame rate in game and change one setting at a time.
- `PerformancePresets`, `GfxSettings`: the presets, the settings they hold, and applying them.
- `Support`: every other mod Auto tunes (`Support.ALL`), the pack's own values, `rules.txt` and `what-auto-changes.txt`.
- `ConfigEdit`: changes single values in TOML, JSON and `.properties` files and leaves everything else in the file as it was.
- `ShaderPicker`: picks the shader pack with Iris.
- `Mods`: which other mods are installed.
- `PresetScreen`, `PresetButton`, `AutoPreset`, `LockButton`, `LockIndicator`, `VanillaLockBorder` and `mixin/`: the menu, the first-launch message and the gold borders.

### Adding a mod
Add an entry to `Support.ALL`: the mod id, the kind of setting it is (`Feature`), its config file and the settings with their four levels. Use the exact names the mod writes in its config, with sections joined by dots. Then run the tests.

### Tests
`src/test/java` holds two programs that run without the game:
- `gg.autosettings.SupportTest` runs Auto's settings for other mods on copies of real config files: every supported mod at once, none, and hundreds of random mixes, each through the presets. It checks that only installed mods' files change, that only the settings Auto names change and stay inside each mod's own range or list of values, that a second run changes nothing, and that Ultra gives back the pack's own values. It also checks `rules.txt` and `pack-values.txt` on small made-up files. Pass it a work folder and one or more config folders to copy from.
- `AutoMatrix` prints the settings Auto picks for 41 different PCs.

## Building
The repository uses NeoForge's ModDevGradle (based on the official 1.21.1 MDK). You need Java 21.

1. Run `gradlew build` (`./gradlew build` on Linux or macOS). The first build downloads Gradle, NeoForge 21.1.265 and Minecraft 1.21.1.
2. The jar is written to `build/libs/auto-settings-adjuster-1.21.1-<version>.jar`. Its manifest has `Implementation-Title: auto_settings_adjuster` and the version.

The mod compiles against Minecraft 1.21.1 with Mojang's names, NeoForge and the libraries NeoForge ships (Mixin, ASM, SLF4J). The only other mod it compiles against is Sodium 0.8.12 (`net.caffeinemc:sodium-neoforge-mod:0.8.12+mc1.21.1`), which Gradle downloads from Sodium's own Maven (maven.caffeinemc.net). Sodium is needed only to compile `LockIndicator` and the gold-border mixins, which run only when Sodium is installed, and it is not packed into the mod. Iris is looked up by name while the game runs, and every other mod only through its config files. When you change the version, change it in both `gradle.properties` (`mod_version`) and `neoforge.mods.toml`.

The build also compiles the two test programs in `src/test/java`. To run them:
- `gradlew autoMatrix`
- `gradlew supportTest --args="<work folder> <config folder>"`, with full paths. You can give more than one config folder. Put single quotes round a folder whose name has spaces: `--args="'C:/test work' 'C:/my pack/config'"`.

Both run in `build/test-programs`, where the game's logger writes its log files.
