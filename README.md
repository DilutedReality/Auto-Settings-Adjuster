<p align="center"><img src="docs/logo.png" width="160" alt=""></p>

# Auto Settings Adjuster

Reads your PC and sets every video setting to match. Then it watches your frame rate in game and changes one setting at a time until the game runs smoothly.

It works on its own. When popular mods such as Sodium, Distant Horizons, Particle Rain or Create are installed, it tunes their costly settings too. None of them is needed.

Client only. Minecraft 1.21.1, NeoForge.

## What it does
- **Auto:** your graphics card, video memory, screen, processor and memory decide each setting. This is the default.
- **In game:** if the game drops under 90 FPS or stutters, Auto lowers one setting. If your monitor or an FPS cap holds the game lower than 90, that limit is the goal instead. A limit set outside the game, such as a laptop's battery saver or a driver frame limit, is recognised too: Auto then leaves your settings alone instead of making the game plainer for nothing. In the first 30 seconds Auto raises one setting if your PC has plenty of room. It changes things only while you are in a menu or standing still.
- **Never looks broken:** Auto never goes so low that mobs vanish close to you, far terrain cuts into nearby chunks, or effects turn into blocks. Only the Viking preset goes lower, for laptops with built-in graphics.
- **Presets:** Pause menu > ⚙ Presets has Auto, Viking, Low, Medium, High and Ultra.
- **Your choices stay yours:** change a setting yourself and Auto leaves it alone. It gets a gold border in Video Settings (the game's own screen, Sodium's, and Reese's Sodium Options'). In Pause > ⚙ Presets you can hand it back to Auto.
- **Shaders (with Iris):** Auto starts on the lightest shader pack you have installed and moves to a heavier one only if your PC has room. Pick a pack yourself and Auto never switches it or turns shaders off.

## Mods it also tunes
When one of these is installed, Auto tunes its costly settings to the same level as the rest. Each one is optional.

- **Renderers:** Sodium, Embeddium
- **Distant terrain:** Distant Horizons, Turbo for Distant Horizons
- **Clouds:** Simple Clouds, Better Clouds, Create: Atmospherics, Distant Horizons, Embeddium Extra
- **Weather particles:** Particle Rain, Weather2, Weatherglass, Visuality, Create: Atmospherics, Simple Clouds
- **Dynamic lights:** LambDynamicLights, Sodium Dynamic Lights, TaCZ gun lights
- **Model detail:** Entity Model Features, 3D Skin Layers, Lodestone
- **Sound:** Sound Physics Remastered
- **Sea:** Create: Atmospherics, Sable Waves
- **Extra effects:** Particle Core, Subtle Effects, Physics Mod, Create, Flywheel, Create Big Cannons, Create: Deep Seas, Crush Depth, Steam 'n' Rails, Loconautics, Create Propulsion, Timeless and Classics Zero, TaCZ Tactical Breaching, Mekanism, Applied Energistics 2, Advanced AE, PneumaticCraft, Tinkers' Construct, Alex's Caves, Mowzie's Mobs, Quark, Supplementaries, Amendments, Better Combat, More Culling, Tide, What Are They Up To, Zombie Awareness, Coasters Immersion

### How it handles other mods
- **Only what costs frame rate:** particle counts, effect distances, and cloud, light and model detail. Auto never hides blocks, mobs or items, never makes sounds silent, and never turns off something you need to play.
- **Two mods for one job:** when two mods both draw clouds, for example, Auto tunes the one that is drawing them. If a mod's own switch for something is off (say, Create: Atmospherics' custom clouds), Auto leaves that mod's settings for it alone.
- **Each mod's own limits:** Auto reads the limits a mod writes in its config ("Range" and "Allowed Values") and stays inside them.
- **The modpack's own values:** the settings a modpack ships with count as the pack's own. On the highest level Auto writes them back. Below that it never goes past them, and anything the pack switched off stays off.

## For modpack makers: configuring it
Auto keeps three files in `config/auto_settings_adjuster/`. Ship the whole folder with your pack.

- **`what-auto-changes.txt`** lists every setting Auto changes in this game, with its value on each level. Read it to see what Auto does in your pack. It is rewritten on every launch, so editing it does nothing.
- **`pack-values.txt`** holds the pack's own value of each setting. Auto fills it in by itself.
- **`rules.txt`** holds your rules. Auto writes it with examples the first time; every example starts with `#`, so nothing is active until you remove the `#`.

The player's own state (`auto_settings_adjuster.txt` and `auto_settings_adjuster-shaders.txt` in the game folder) belongs to each player. Don't ship those two.

### The pack's own values
You don't have to do anything for this. Set each mod's config the way your pack should look on a strong PC. The first time Auto sees a setting, it takes that value as the pack's own. If you change a setting later, in the file or in the mod's menu, Auto notices at the next launch and takes the new value as the pack's own. Auto writes the other mods' settings again at every launch, so a pack update or a newly added mod counts from the next launch on.

One exception: if your new value is one Auto itself wrote shortly before (for example an effect Auto had switched off on Low), Auto can't tell it apart from its own write. Then add a `values:` or `skip:` rule, or remove that setting's line from `pack-values.txt` so Auto reads it again.

Before you copy your config folder into the pack, choose **Ultra** in Pause > ⚙ Presets: on Ultra almost every setting holds the pack's own value again. A few are always picked per PC, such as Distant Horizons' distance and threads and Sound Physics' ray counts. Auto sets those on each player's PC anyway.

### rules.txt
One rule per line. The file is the mod's config file name inside `config/` (subfolders too, like `visuality/config.toml`). The setting is its name, with sections joined by dots, as `what-auto-changes.txt` shows it. Changes take effect at the next launch. (On a player's very first launch Auto tunes everything once it has looked at the PC, and some mods only read their settings at start, so a few changes show after one restart.)

```
# Never change one mod (its mod id):
skip: tacz

# Never change one setting:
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

The kinds are: `leaves`, `terrain`, `clouds`, `weather`, `lights`, `models`, `effects`, `sound` and `sea`. Files can be `.toml`, `.json`, `.json5` or `.properties`. A line Auto doesn't understand is named in the game log, and the other lines still work.

### The levels
Each kind of setting has four levels: light, reduced, high and full. Full is the pack's own value. Roughly, Viking and Low use light, Medium uses reduced, High uses high and Ultra uses full. Auto picks each kind separately for each PC, so a PC with a strong graphics card and a weak processor can get full clouds and reduced sound.

## Compatibility
- NeoForge 1.21.1. Client only: on a server it does nothing, and players don't need it to join.
- Every other mod is optional. Auto changes only mods that are installed, and only the settings it names in `what-auto-changes.txt`.
- It never adds a setting a mod doesn't have. If a setting appears twice in a file, Auto leaves it alone.

## Source and bug reports
The source is on [GitHub](https://github.com/DilutedReality/Auto-Settings-Adjuster) under the MIT licence. Please report problems in its [issues](https://github.com/DilutedReality/Auto-Settings-Adjuster/issues). Add your `latest.log` and, if it is about another mod, your `config/auto_settings_adjuster/what-auto-changes.txt`.

## Pictures

![](docs/screenshots/1-presets.jpg)

![](docs/screenshots/2-presets-fps.jpg)

## The source
`src/main/java/gg/autosettings`:
- `HardwareTiers`, `SmartTune`: read the PC (graphics card, video memory, screen, processor, memory) and pick each setting.
- `FpsTuner`, `TuneLadder`: measure the frame rate in game and change one setting at a time.
- `PerformancePresets`, `GfxSettings`: the presets, the settings they hold, and applying them.
- `Support`: every other mod Auto tunes (`Support.ALL`), the pack's own values, `rules.txt` and `what-auto-changes.txt`.
- `ConfigEdit`: changes single values in TOML, JSON and `.properties` files and leaves everything else in the file as it was.
- `ShaderPicker`: picks the shader pack with Iris.
- `Mods`: which other mods are installed. Nothing in Auto needs any of them.
- `PresetScreen`, `PresetButton`, `AutoPreset`, `LockButton`, `LockIndicator`, `VanillaLockBorder` and `mixin/`: the menu, the first-launch message and the gold borders.

### Adding a mod
Add an entry to `Support.ALL`: the mod id, the kind of setting it is (`Feature`), its config file and the settings with their four levels. Use the exact names the mod writes in its config, sections joined with dots. Then run the tests.

### Tests
`src/test/java` holds two programs that run without the game:
- `gg.autosettings.SupportTest` runs Auto's settings for other mods on copies of real config files: every supported mod at once, none, and hundreds of random mixes, each through the presets. It checks that only installed mods' files change, only the settings Auto names, never outside a mod's own range or list of values, that a second run changes nothing, and that Ultra gives back the pack's own values. It also checks `rules.txt` and `pack-values.txt` on small made-up files. Pass a work folder and one or more config folders to copy from.
- `AutoMatrix` prints the settings Auto picks for 41 different PCs.

## Building
There is no Gradle build in this repository yet. The jar is compiled with `javac --release 21` against Minecraft 1.21.1 with Mojang's names and NeoForge 21.1 (the classes of a NeoForge development setup), the libraries NeoForge ships (Mixin, ASM, SLF4J) and Sodium 0.8. Sodium is needed only to compile `LockIndicator`, the gold border in Sodium's video settings, which runs only when Sodium is installed. Iris is looked up by name while the game runs, and every other mod only through its config files. The classes and `src/main/resources` are then packed into a jar whose manifest has `Implementation-Title: auto_settings_adjuster` and the version from `neoforge.mods.toml`.