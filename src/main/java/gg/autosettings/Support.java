package gg.autosettings;

import gg.autosettings.ConfigEdit.Change;
import gg.autosettings.ConfigEdit.Doc;
import gg.autosettings.ConfigEdit.Fmt;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.function.Function;

/**
 * The costly settings of other mods that Auto tunes. No entry is needed: each one is used only when its mod is
 * installed and its config file is there, and each touches only the keys named here, in their exact sections. Any
 * combination of these mods works.
 *
 * <h2>Levels</h2>
 * Every entry follows one level, 0 light, 1 reduced, 2 high, 3 full, taken from the settings Auto picked for the PC
 * ({@link Feature#level}). The full level is the pack's own value.
 *
 * <h2>The pack's own values</h2>
 * The value a setting has in the mod's config before Auto first changes it counts as the pack's own value (kept in
 * config/auto_settings_adjuster/pack-values.txt). At the full level Auto writes that value back; below it Auto never
 * goes past it, and a feature the pack switched off stays off. Amounts are shares of the pack's value, so a pack that
 * halves a mod's particles gets half of that on Low too. When a setting changes in a mod's config without Auto (a
 * modpack update, the player in the mod's own menu), the new value becomes the pack's own.
 *
 * <h2>Which mod is in charge</h2>
 * Several mods can draw the same thing (clouds, weather, dynamic lights). Each entry may name the switch in its own
 * mod's config that decides whether that mod draws it at all ({@link Master}); a mod whose switch is off is left
 * alone. All mods that are in charge follow the same level, so the one the player sees changes, whichever it is.
 *
 * <h2>The modpack's rules</h2>
 * config/auto_settings_adjuster/rules.txt can skip mods or settings, give a setting its own values per level, add
 * settings of mods Auto does not know, and name the mods in charge of a kind of thing. What Auto does in a game is
 * written to config/auto_settings_adjuster/what-auto-changes.txt on every launch.
 *
 * <h2>Nothing that breaks the look</h2>
 * Only amounts, distances, detail and extra effects are lowered. Nothing here switches off a mod's main drawing
 * (terrain, entities, the sky, water, a mod's own blocks), and lights that players rely on to see stay on.
 */
public final class Support {
  private Support() {}

  /** Auto's own folder in the config folder. A modpack ships it with the rest of its config. */
  public static final String DIR = "auto_settings_adjuster";

  /** What a group of settings controls. */
  public enum Feature {
    RENDERER("Leaves and weather", "leaves"),
    FAR_TERRAIN("Distant terrain", "terrain"),
    CLOUDS("Clouds", "clouds"),
    WEATHER("Weather particles", "weather"),
    LIGHTS("Dynamic lights", "lights"),
    MODELS("Model detail", "models"),
    EFFECTS("Extra effects", "effects"),
    SOUND("Sound", "sound"),
    SEA("Sea", "sea"),
    OTHER("Other", "other");

    public final String label, word;
    Feature(String label, String word) { this.label = label; this.word = word; }

    /** This kind's level for these settings: 0 light, 1 reduced, 2 high, 3 full. */
    public int level(GfxSettings s) {
      return switch (this) {
        case RENDERER -> "FANCY".equalsIgnoreCase(s.sodiumDetail) ? 3 : 0;
        case FAR_TERRAIN -> s.dhExtras >= 2 ? 3 : s.dhExtras == 1 ? 1 : 0;
        case CLOUDS -> "FANCY".equals(s.clouds) ? 3 : "FAST".equals(s.clouds) ? 1 : 0;
        case WEATHER -> s.weatherParticles >= 0.9 ? 3 : s.weatherParticles >= 0.6 ? 2 : s.weatherParticles >= 0.35 ? 1 : 0;
        case LIGHTS -> "fancy".equalsIgnoreCase(s.dynLights) ? 3 : "fast".equalsIgnoreCase(s.dynLights) ? 1 : 0;
        case MODELS -> s.emfLod <= 12 ? 0 : s.emfLod <= 16 ? 1 : s.emfLod <= 20 ? 2 : 3;
        case EFFECTS, OTHER -> Math.max(0, Math.min(3, s.fxDetail));
        case SOUND -> !s.soundPhysics || s.soundRays <= 8 ? 0 : s.soundRays <= 12 ? 1 : s.soundRays <= 20 ? 2 : 3;
        case SEA -> Math.max(0, Math.min(3, s.waveQuality));
      };
    }

    static Feature byWord(String w) {
      for (Feature f : values()) if (f.word.equalsIgnoreCase(w.trim()) || f.name().equalsIgnoreCase(w.trim())) return f;
      return null;
    }
  }

  // ------------------------------------------------------------------ how a value is worked out

  /** How the value to write is found. */
  public sealed interface Want permits Fixed, Steps, Share, Capped {}

  /**
   * Written as it is: a value Auto picks for the PC itself (a distance, a thread count). key: its name in GfxSettings,
   * under which a value the player set in the mod's own menu is kept (see {@link #playerChanges}).
   */
  public record Fixed(Object value, String key) implements Want {}

  /**
   * One value per level (light, reduced, high, full). With cap (Auto's own table) the last value is the mod's usual
   * value and the pack's own value replaces it, and the lower ones never go past the pack's value. Without cap (a
   * modpack's rules) the values are written as given; {@link #PACK} in them means the pack's own value.
   */
  public record Steps(int level, Object[] steps, boolean cap) implements Want {}

  /** A share of the pack's own value (of usual while that is not known). ladder: the shares of the lower levels. */
  public record Share(double factor, double usual, double[] ladder) implements Want {}

  /** A value Auto picks for the PC, but never past the pack's own value; top = write the pack's own value. */
  public record Capped(Object value, boolean top) implements Want {}

  public record Setting(String path, Want want) {}

  /** In a modpack's values: the pack's own value. */
  public static final Object PACK = new Object() { @Override public String toString() { return "pack"; } };

  static int clampLevel(int l) { return Math.max(0, Math.min(3, l)); }

  static Setting fixed(String path, Object v, String key) { return new Setting(path, new Fixed(v, key)); }

  static Setting st(String path, int level, Object v0, Object v1, Object v2, Object v3) {
    return new Setting(path, new Steps(clampLevel(level), new Object[]{v0, v1, v2, v3}, true));
  }

  /** On from this level up: true costs frame rate (at the full level the pack decides). */
  static Setting on(String path, int level, int from) { return st(path, level, 0 >= from, 1 >= from, 2 >= from, true); }

  /** A switch whose true is the cheap side (a "fast" mode): true up to this level, the pack's own value above. */
  static Setting cheapTrue(String path, int level, int upTo) { return st(path, level, 0 <= upTo, 1 <= upTo, 2 <= upTo, false); }

  /** A share of the pack's own value per level (the full level is all of it). Shares above 1 for "higher is cheaper". */
  static Setting share(String path, int level, double usual, double f0, double f1, double f2) {
    double[] ladder = {f0, f1, f2};
    int l = clampLevel(level);
    return new Setting(path, new Share(l >= 3 ? 1.0 : ladder[l], usual, ladder));
  }

  /** A share of the pack's own value that follows one of Auto's own numbers (factor 1 = all of it). */
  static Setting scale(String path, double factor, double usual) {
    return new Setting(path, new Share(Math.max(0, Math.min(1, factor)), usual, null));
  }

  static Setting capped(String path, Object value, boolean top) { return new Setting(path, new Capped(value, top)); }

  /** An exact path that falls back to the key anywhere in the file (once), for a mod version that moved it. */
  static String p(String path) {
    int dot = path.lastIndexOf('.');
    return dot < 0 ? path : path + "|?" + path.substring(dot + 1);
  }

  // ------------------------------------------------------------------ the table

  /**
   * One mod's settings in one file. mods: mod ids, "a|b" = any of them. file: relative to the config folder, "a|b" =
   * whichever of these exist. master: the switch in the mod's own config that decides whether it draws this at all.
   */
  public record Entry(String mods, String name, Feature feature, String file, Fmt fmt,
                      Function<GfxSettings, List<Setting>> settings, Master master) {
    String key() { return name + " / " + feature.word; }
  }

  /** The mod draws this only while one of these switches in its own config is on. Read, and never changed by Auto. */
  public record Master(List<String> paths, Function<String, Boolean> on) {}

  static Master whenOn(String... paths) { return new Master(List.of(paths), v -> !"false".equalsIgnoreCase(v)); }

  static Master unless(String path, String offValue) { return new Master(List.of(path), v -> !offValue.equalsIgnoreCase(v)); }

  private static Entry e(String mods, String name, Feature f, String file, Function<GfxSettings, List<Setting>> s) {
    return new Entry(mods, name, f, file, ConfigEdit.fmtOf(file.split("\\|")[0]), s, null);
  }

  private static Entry e(String mods, String name, Feature f, String file, Master m, Function<GfxSettings, List<Setting>> s) {
    return new Entry(mods, name, f, file, ConfigEdit.fmtOf(file.split("\\|")[0]), s, m);
  }

  static int fx(GfxSettings s) { return Feature.EFFECTS.level(s); }

  private static final String DH_CLOUDS = p("client.advanced.graphics.genericRendering.enableCloudRendering");

  public static final List<Entry> ALL = List.of(
      // ---------------- leaves and rain quality (Sodium or Embeddium; never both)
      e("sodium", "Sodium", Feature.RENDERER, "sodium-options.json", s -> { int l = Feature.RENDERER.level(s); return List.of(
          st("quality.leaves_quality|?leaves_quality", l, "FAST", "FAST", "FAST", "FANCY"),
          st("quality.weather_quality|?weather_quality", l, "FAST", "FAST", "FAST", "FANCY")); }),
      e("embeddium", "Embeddium", Feature.RENDERER, "embeddium-options.json", s -> { int l = Feature.RENDERER.level(s); return List.of(
          st("quality.leaves_quality|?leaves_quality", l, "FAST", "FAST", "FAST", "FANCY"),
          st("quality.weather_quality|?weather_quality", l, "FAST", "FAST", "FAST", "FANCY")); }),

      // ---------------- far terrain. Its distance, detail and threads are picked for the PC (like render distance).
      e("distanthorizons", "Distant Horizons", Feature.FAR_TERRAIN, "DistantHorizons.toml", s -> { int l = Feature.FAR_TERRAIN.level(s); return List.of(
          fixed(p("client.advanced.graphics.quality.lodChunkRenderDistanceRadius"), s.dhRadius, "dhRadius"),
          fixed(p("client.advanced.graphics.quality.verticalQuality"), s.dhVertical, "dhVertical"),
          fixed(p("client.advanced.graphics.quality.horizontalQuality"), s.dhHorizontal, "dhHorizontal"),
          fixed(p("common.multiThreading.numberOfThreads"), s.dhThreads, "dhThreads"),
          on(p("client.advanced.graphics.enableSsao"), l, 3),
          on(p("client.advanced.graphics.enableAntiAliasing"), l, 1),
          st(p("client.advanced.graphics.quality.transparency"), l, "DISABLED", "COMPLETE", "COMPLETE", "COMPLETE"),
          st(p("client.advanced.graphics.quality.vanillaFadeMode"), l, "SINGLE_PASS", "DOUBLE_PASS", "DOUBLE_PASS", "DOUBLE_PASS"),
          st(p("client.advanced.graphics.quality.lodBiomeBlending"), l, 1, 3, 3, 3),
          st(p("client.advanced.graphics.quality.maxHorizontalResolution"), l, "TWO_BLOCKS", "BLOCK", "BLOCK", "BLOCK"),
          on(p("client.advanced.graphics.texture.enableTexturedLods"), l, 1)); }),
      e("dhturbo", "Turbo for Distant Horizons", Feature.FAR_TERRAIN, "dhturbo-common.toml", s -> List.of(
          fixed("threads|?threads", s.dhTurboThreads >= 0 ? s.dhTurboThreads : s.dhThreads >= 4 ? 0 : s.dhThreads, "dhTurboThreads"))), // 0 = its own choice

      // ---------------- clouds: every mod that draws clouds follows the game's cloud setting
      e("distanthorizons", "Distant Horizons", Feature.CLOUDS, "DistantHorizons.toml", whenOn(DH_CLOUDS), s -> { int l = Feature.CLOUDS.level(s); return List.of(
          on(DH_CLOUDS, l, 1),
          on(p("client.advanced.graphics.genericRendering.enableMultiLayerClouds"), l, 3)); }),
      e("aeronauticswinds", "Create: Atmospherics", Feature.CLOUDS, "aeronauticswinds-client.toml", whenOn("clouds.enableCustomClouds"), s -> List.of(
          st("clouds.cloudStyle", Feature.CLOUDS.level(s), "VANILLA", "VANILLA", "SMOOTH", "SMOOTH"))),
      e("simpleclouds", "Simple Clouds", Feature.CLOUDS, "simpleclouds-client.toml", whenOn("debug.renderClouds"), s -> { int l = Feature.CLOUDS.level(s); return List.of(
          st("performance.levelOfDetail", l, "LOW", "MEDIUM", "HIGH", "HIGH"),
          on("visual.transparency", l, 3),
          on("visual.shadedClouds", l, 1),
          share("performance.transparencyRenderDistancePercentage", l, 50, 0.4, 0.7, 1.0),
          share("performance.mesh_generation.framesToGenerateMesh", l, 5, 2.0, 1.4, 1.0)); }),
      e("betterclouds", "Better Clouds", Feature.CLOUDS, "betterclouds-v1.json", whenOn("enabled"), s -> List.of(
          share("distance", Feature.CLOUDS.level(s), 4.0, 0.5, 0.75, 1.0))),
      // (Embeddium Extra is a fork of Sodium Extra with the same file; the two are never installed together)
      e("sodium_extra", "Sodium Extra", Feature.CLOUDS, "sodium-extra-options.json", s -> List.of(
          share("extra_settings.cloud_distance", Feature.CLOUDS.level(s), 100, 0.5, 0.75, 1.0))),
      e("embeddium_extra", "Embeddium Extra", Feature.CLOUDS, "sodium-extra-options.json", s -> List.of(
          share("extra_settings.cloud_distance", Feature.CLOUDS.level(s), 100, 0.5, 0.75, 1.0))),
      e("dsurround", "Dynamic Surroundings", Feature.CLOUDS, "dsurround/dsurround.json", whenOn("weatherOptions.enableDynamicClouds"), s -> List.of(
          share("weatherOptions.cloudDistance", Feature.CLOUDS.level(s), 24, 0.5, 0.75, 1.0))),

      // ---------------- weather particles: a share of the pack's own amounts (never none: rain stays visible)
      e("aeronauticswinds", "Create: Atmospherics", Feature.WEATHER, "aeronauticswinds-client.toml",
          whenOn("particles.enableStormEffects", "particles.enableWeatherEventVisuals", "particles.enableWindParticles"), s -> List.of(
          scale("particles.stormEffectAmount", s.weatherParticles, 1.0),
          scale("particles.weatherEventAmount", s.weatherParticles, 1.0),
          scale("particles.windParticleAmount", s.weatherParticles, 0.65))),
      e("particlerain", "Particle Rain", Feature.WEATHER, "particlerain/config.json", s -> List.of(
          scale("perf.particleAmount", Math.max(0.3, s.weatherParticles), 1500),
          scale("perf.particleDistance", 0.5 + s.weatherParticles / 2, 16))),
      e("weather2", "Weather2", Feature.WEATHER, "Weather2/Particle.toml", s -> List.of(
          scale("general.Particle_effect_rate", Math.max(0.3, s.weatherParticles), 1.0),
          scale("general.Precipitation_Particle_effect_rate", Math.max(0.3, s.weatherParticles), 0.7))),
      e("simpleclouds", "Simple Clouds", Feature.WEATHER, "simpleclouds-client.toml", whenOn("debug.renderClouds"), s -> List.of(
          on("performance.stormFogLightningFlashes", Feature.WEATHER.level(s), 1))),
      e("weatherglass", "Weatherglass", Feature.WEATHER, "weatherglass.properties", s -> List.of(
          scale("rain_amount", s.glassFx / 2.0, 2), scale("snow_amount", s.glassFx / 2.0, 2), scale("dust_amount", s.glassFx / 2.0, 2))),
      e("visuality", "Visuality", Feature.WEATHER, "visuality/config.toml", whenOn("waterCircle.enabled"), s -> List.of(
          scale("waterCircle.density", s.waterCircles / 16.0, 16))),
      // Dynamic Surroundings draws rain and snow as drops near the player, and mist over swamps
      e("dsurround", "Dynamic Surroundings", Feature.WEATHER, "dsurround/dsurround.json",
          whenOn("weatherOptions.enableParticlePrecipitation", "weatherOptions.enableGroundFog"), s -> List.of(
          scale("weatherOptions.precipitationDensity", Math.max(0.3, s.weatherParticles), 100),
          scale("weatherOptions.precipitationRange", 0.5 + s.weatherParticles / 2, 14),
          st("weatherOptions.groundFogQuality", Feature.WEATHER.level(s), "FAST", "FAST", "FANCY", "FANCY"))),

      // ---------------- dynamic lights (they stay on: players use a held torch to see)
      e("lambdynlights", "LambDynamicLights", Feature.LIGHTS, "lambdynlights.toml", unless("mode", "off"), s -> { int l = Feature.LIGHTS.level(s); return List.of(
          st("mode", l, "fastest", "fast", "fast", "fancy"),
          share("adaptive_ticking.slow", l, 5, 0.6, 0.8, 1.0),
          share("adaptive_ticking.slower", l, 8, 0.625, 0.75, 1.0)); }),
      e("sodium_dynamic_lights", "Sodium Dynamic Lights", Feature.LIGHTS, "sodiumdynamiclights-client.toml", unless("sodiumdynamiclights.mode", "OFF"), s -> List.of(
          st("sodiumdynamiclights.mode", Feature.LIGHTS.level(s), "SLOW", "FAST", "FAST", "REALTIME"))),
      // gun flashes as real block light: every shot rebuilds chunks, the costliest gun effect in automatic fire
      e("tacz_x_guns_lights_addon", "TaCZ gun lights", Feature.LIGHTS, "tacz_x_guns_lights_addon-client.toml", s -> { int l = Feature.LIGHTS.level(s); return List.of(
          on("muzzle_flash.enabled", l, 1),
          on("bullet_trail.enabled", l, 3),
          share("bullet_tracer.stepBlocks", l, 3.0, 2.67, 2.0, 2.0)); }),

      // ---------------- model detail (models stay; only how far out they animate in full detail)
      e("entity_model_features", "Entity Model Features", Feature.MODELS, "entity_model_features.json", s -> List.of(
          capped("?animationLODDistance", s.emfLod, Feature.MODELS.level(s) >= 3))),
      e("skinlayers3d", "3D Skin Layers", Feature.MODELS, "skinlayers.json", s -> List.of(
          share("renderDistanceLOD", Feature.MODELS.level(s), 14, 0.6, 0.8, 1.0))),
      e("lodestone", "Lodestone", Feature.MODELS, "lodestone-client.toml", s -> List.of(
          share(p("model.lod_distance_multiplier"), Feature.MODELS.level(s), 1.0, 0.5, 0.75, 1.0))),
      // how often random and emissive textures are checked again (left alone when the pack has it on Never)
      e("entity_texture_features", "Entity Texture Features", Feature.MODELS, "entity_texture_features.json",
          unless("textureUpdateFrequency_V2", "Never"), s -> List.of(
          st("textureUpdateFrequency_V2", Feature.MODELS.level(s), "Slow", "Average", "Fast", "Fast"))),

      // ---------------- sound (sounds are never silenced: only how much work goes into echo and muffling)
      e("sound_physics_remastered", "Sound Physics Remastered", Feature.SOUND, "sound_physics_remastered/soundphysics.properties", s -> { int l = Feature.SOUND.level(s); return List.of(
          st("enabled", s.soundPhysics ? 3 : 0, false, true, true, true),
          capped("environment_evaluation_ray_count", s.soundRays, false),
          capped("environment_evaluation_ray_bounces", s.soundBounces, false),
          capped("max_occlusion_rays", s.soundOcclusionRays, false),
          cheapTrue("strict_occlusion", l, 1),
          on("sound_direction_evaluation", l, 1),
          share("max_sound_processing_distance", l, 512.0, 0.5, 0.75, 1.0)); }),
      e("dsurround", "Dynamic Surroundings", Feature.SOUND, "dsurround/dsurround.json", whenOn("enhancedSounds.enableEnhancedSounds"), s -> { int l = Feature.SOUND.level(s); return List.of(
          share("enhancedSounds.reverbRays", l, 32, 0.5, 0.75, 1.0),
          share("enhancedSounds.reverbBounces", l, 4, 0.5, 0.75, 1.0),
          cheapTrue("enhancedSounds.simplifiedSharedAirspace", l, 1)); }),

      // ---------------- sea and plants (Create: Atmospherics), ship wakes (Sable Waves)
      e("aeronauticswinds", "Create: Atmospherics", Feature.SEA, "aeronauticswinds-client.toml", s -> { int l = Feature.SEA.level(s); return List.of(
          capped("ocean.waterWaveQuality", Math.max(1, Math.min(3, s.waveQuality)), s.waveQuality >= 3),
          on("ocean.seaFoam", l, 2), on("ocean.oceanSpray", l, 2), on("ocean.hullSpray", l, 2),
          on("ocean.greenWater", l, 2), on("ocean.shipWakes", l, 2), on("particles.riverParticles", l, 2),
          // far rain curtains look like hard grey lines with shaders: only without them
          st("particles.distantRainCurtains", s.skyExtras && !s.shaders ? 3 : 0, false, false, false, true),
          st("atmosphere.foliageSway", s.foliageSway ? 3 : 0, false, false, false, true)); }),
      e("sablewaves", "Sable Waves", Feature.SEA, "sablewaves.json", s -> List.of(
          scale("?maxWakeParticlesPerTick", s.wakeParticles / 160.0, 160),
          scale("?particleDensity", s.sprayDensity, 1.0))),

      // ---------------- extra effects of other mods (0 light, 1 reduced, 2 high, 3 full)
      e("aeronauticswinds", "Create: Atmospherics", Feature.EFFECTS, "aeronauticswinds-client.toml", s -> { int l = fx(s); return List.of(
          on("ocean.deckWash", l, 1), // (shorelineSwash stays: it also draws a tsunami flooding the land;
          // updraft particles stay too: they are the only way to see where a thermal lifts a glider)
          on("particles.enableGliderTrailParticles", l, 1),
          on("atmosphere.enableColdBreath", l, 1)); }),
      e("particle_core", "Particle Core", Feature.EFFECTS, "particle_core_config.toml", s -> { int l = fx(s); return List.of(
          share("maxParticlesPerSheet", l, 16384, 0.5, 0.75, 1.0),
          share("particleRenderDistanceMultiplier", l, 1.0, 0.75, 0.85, 1.0),
          st("reduceDecreasedChance", l, 0.3, 0.15, 0.0, 0.0)); }), // only while the game's particles are on Decreased
      e("subtle_effects", "Subtle Effects", Feature.EFFECTS, "subtle_effects/general.toml", s -> List.of(
          share("particleRenderDistance", fx(s), 5, 0.6, 0.8, 1.0))),
      e("subtle_effects", "Subtle Effects", Feature.EFFECTS, "subtle_effects/environment.toml", s -> { int l = fx(s); return List.of(
          share("fireflies.defaultDensity", l, 3, 0.34, 0.67, 1.0),
          share("waterfalls.mediumWaterfallParticleDensity", l, 1.0, 0.4, 0.7, 1.0),
          share("waterfalls.largeWaterfallParticleDensity", l, 1.0, 0.4, 0.7, 1.0)); }),
      e("physicsmod", "Physics Mod", Feature.EFFECTS, "physicsmod/physics_client_config.json", s -> { int l = fx(s); return List.of(
          share("maxPhysicsObjects", l, 10000, 0.2, 0.5, 1.0),
          share("blockPhysicsRange", l, 96, 0.5, 0.67, 1.0),
          share("bannerPhysicsRange", l, 48, 0.5, 0.67, 1.0),
          share("vineRange", l, 32, 0.5, 0.75, 1.0),
          share("snowTrackDistance", l, 48, 0.5, 0.67, 1.0),
          on("liquidPhysics", l, 1)); }),
      e("flywheel", "Flywheel", Feature.EFFECTS, "flywheel-client.toml", s -> List.of(
          st(p("flw_backends.lightSmoothness"), fx(s), "TRI_LINEAR", "TRI_LINEAR", "SMOOTH", "SMOOTH"))),
      e("create", "Create", Feature.EFFECTS, "create-client.toml", s -> { int l = fx(s); return List.of(
          share(p("client.fanParticleDensity"), l, 0.5, 0.3, 0.6, 1.0),
          share(p("client.filterItemRenderDistance"), l, 10.0, 0.6, 0.8, 1.0)); }),
      // Create: Deep Seas: its coloured lights stay on (submarines would go dark); fewer of them, at lower resolution
      e("create_submarine", "Create: Deep Seas", Feature.EFFECTS, "create_submarine-vortex.toml", whenOn("vortex.enabled"), s -> { int l = fx(s); return List.of(
          share("lights.maxLights", l, 256, 0.25, 0.5, 1.0),
          share("lights.lightDistance", l, 64, 0.5, 0.75, 1.0),
          st("lights.lightResolution", l, "HALF", "HALF", "FULL", "FULL"), // never QUARTER: lights turn blocky
          on("lights.shadows", l, 2), on("lights.bloom", l, 2),
          on("mist.mist", l, 1),
          share("mist.maxPuffs", l, 1500, 0.2, 0.5, 1.0),
          st("styles.waterStyle", l, "SUN_RAYS", "SUN_RAYS", "ALL_RAYS", "ALL_RAYS"),
          st("styles.mistStyle", l, "PUFFS", "PUFFS", "VOXEL", "VOXEL"),
          st("styles.motesStyle", l, "NONE", "NONE", "PLANKTON", "PLANKTON")); }),
      e("crush_depth", "Crush Depth", Feature.EFFECTS, "crush_depth-client.toml", s -> { int l = fx(s); return List.of(
          share(p("currents.particleSamples"), l, 48, 1 / 3.0, 2 / 3.0, 1.0),
          share(p("currents.particleReach"), l, 24, 0.5, 0.67, 1.0)); }),
      e("loconautics", "Loconautics", Feature.EFFECTS, "loconautics-client.toml", s -> List.of(
          share(p("blocks.smokestack.particlesPerTick"), fx(s), 0.8, 0.5, 0.75, 1.0))),
      e("railways", "Steam 'n' Rails", Feature.EFFECTS, "railways-client.toml", s -> List.of(
          on(p("client.smoke.cartoon.spawnFasterPuffs"), fx(s), 2))),
      // Create Big Cannons repeats its key names in several sections: each one is named exactly
      e("createbigcannons", "Create Big Cannons", Feature.EFFECTS, "createbigcannons-client.toml", s -> { int l = fx(s); return List.of(
          share("client.fluidBlobParticleCount", l, 20, 0.4, 0.7, 1.0),
          on("client.bigCannonBlast.showExtraSmoke", l, 1),
          on("client.bigCannonBlast.showExtraFlames", l, 1),
          on("client.flakClouds.showExtraFlames", l, 1),
          on("client.shrapnelClouds.showExtraFlames", l, 1),
          on("client.fluidShellClouds.showExtraFlames", l, 1),
          on("client.flakClouds.showExtraShockwave", l, 2),
          on("client.flakClouds.showExtraTrails", l, 2),
          on("client.shrapnelClouds.showExtraShockwave", l, 2),
          on("client.fluidShellClouds.showExtraShockwave", l, 2),
          on("client.shellExplosions.showExtraTrails", l, 2)); }),
      e("tacz", "Timeless and Classics Zero", Feature.EFFECTS, "tacz-client.toml|tacz/tacz-client.toml", s -> { int l = fx(s); return List.of(
          share(p("render.BulletHoleParticleLife"), l, 400, 0.25, 0.5, 1.0),
          share(p("render.HitParticleMaxDistance"), l, 64, 0.375, 0.625, 1.0),
          on(p("render.RenderMuzzleSmoke"), l, 1),
          on(p("render.HitExtraParticleEnable"), l, 1)); }),
      // TaCZ Tactical Breaching: the highest level is the mod's own default. Its shell casings are spawned by the
      // world, so on a server only the server's file counts; in singleplayer this one does.
      e("tacz_tactical_breaching", "TaCZ Tactical Breaching", Feature.EFFECTS, "tacz_tactical_breaching-common.toml", s -> { int l = fx(s); return List.of(
          share(p("shell_casings.maxNearbyCasings"), l, 80, 0.25, 0.5, 1.0),
          share(p("impact_smoke.impactSmokeAmount"), l, 6, 1 / 3.0, 2 / 3.0, 1.0),
          share(p("impact_smoke.maxImpactParticlesPerSecond"), l, 180, 1 / 3.0, 2 / 3.0, 1.0),
          share(p("bullet_decals.maxImpactDecals"), l, 300, 0.2, 0.5, 1.0),
          share(p("bullet_decals.maxDecalsPerChunk"), l, 100, 0.25, 0.5, 1.0),
          share(p("bullet_decals.maxImpactDecalsPerChunk"), l, 50, 0.3, 0.6, 1.0),
          share(p("blood_effects.bloodDensity"), l, 1.0, 0.4, 0.7, 1.0),
          on(p("blood_effects.bloodPhysicsEnabled"), l, 2),
          share(p("physical_debris.maxDebrisPerChunk"), l, 120, 0.25, 0.5, 1.0),
          st(p("muzzle_smoke.smokeQuality"), l, "LOW", "LOW", "MEDIUM", "MEDIUM"),
          share(p("muzzle_smoke.maxActiveMuzzleSmoke"), l, 96, 0.25, 0.5, 1.0),
          share(p("muzzle_smoke.maxSmokeParticlesPerSecond"), l, 45, 1 / 3.0, 2 / 3.0, 1.0),
          on(p("indoor_smoke.enableIndoorSmoke"), l, 2),
          share(p("glass_shards.glassShardAmount"), l, 12, 1 / 3.0, 2 / 3.0, 1.0),
          share(p("glass_shards.maxGlassShardsPerChunk"), l, 80, 0.25, 0.5, 1.0),
          share(p("shockwave_dust.maxShockwaveParticles"), l, 180, 1 / 3.0, 2 / 3.0, 1.0),
          on(p("burn_marks.enableHeatResidue"), l, 2)); }),
      e("mekanism", "Mekanism", Feature.EFFECTS, "Mekanism/client.toml", s -> { int l = fx(s); return List.of(
          share(p("rendering.particle.radiationParticleCount"), l, 100, 0.3, 0.6, 1.0), // the mod's own default is 100
          share(p("rendering.particle.radiationParticleRadius"), l, 30, 0.5, 0.75, 1.0),
          on(p("rendering.particle.machineEffects"), l, 1),
          share(p("rendering.berRange"), l, 256, 0.375, 0.5, 1.0)); }), // never below 96 blocks
      e("tconstruct", "Tinkers' Construct", Feature.EFFECTS, "tconstruct-client.toml", s -> List.of(
          share(p("client.maxSmelteryItemQuads"), fx(s), 3500, 0.3, 0.6, 1.0))),
      e("lodestone", "Lodestone", Feature.EFFECTS, "lodestone-client.toml", s -> List.of(
          on(p("graphics.particle.screen_particles"), fx(s), 1))),
      e("mowziesmobs", "Mowzie's Mobs", Feature.EFFECTS, "mowziesmobs-client.toml", s -> List.of(
          on(p("client.umvuthana_footprints"), fx(s), 2))),
      e("alexscaves", "Alex's Caves", Feature.EFFECTS, "alexscaves-client.toml", s -> List.of(
          on(p("visuals.ambersol_shines"), fx(s), 1))),
      e("moreculling", "More Culling", Feature.EFFECTS, "moreculling.toml", s -> List.of(
          share("itemFrameLODRange|?itemFrameLODRange", fx(s), 16, 0.5, 0.75, 1.0))),
      e("bettercombat", "Better Combat", Feature.EFFECTS, "bettercombat/client.json5", s -> List.of(
          on("?isShowingWeaponTrails", fx(s), 1))),
      e("watut", "What Are They Up To", Feature.EFFECTS, "watut-client.toml", s -> List.of(
          share(p("general.tickReceiveAndRenderRateOfGUIUpdates"), fx(s), 10, 3.0, 2.0, 1.0))),
      e("tide", "Tide", Feature.EFFECTS, "tide/tide_client.json", s -> List.of(
          on("general.ambientVoidParticles|?ambientVoidParticles", fx(s), 1))),
      e("visuality", "Visuality", Feature.EFFECTS, "visuality/particle_emitters/block_ambient.json", s -> List.of(
          share("interval", fx(s), 10, 2.0, 1.5, 1.0))), // the top-level one only: entries[] have their own
      e("visuality", "Visuality", Feature.EFFECTS, "visuality/particle_emitters/entity_hit.json", s -> List.of(
          share("max_amount", fx(s), 20, 0.25, 0.5, 1.0))),
      e("coasters_immersion", "Coasters Immersion", Feature.EFFECTS, "coasters_immersion-client.toml", s -> { int l = fx(s); return List.of(
          on(p("speed_fx.motion_blur"), l, 2),
          on(p("speed_fx.streaks"), l, 2)); }),
      e("amendments", "Amendments", Feature.EFFECTS, "amendments-client.toml", s -> { int l = fx(s); return List.of(
          cheapTrue(p("lantern.fast_lanterns"), l, 0),
          on(p("projectiles.extra_particles"), l, 1)); }),
      e("supplementaries", "Supplementaries", Feature.EFFECTS, "supplementaries-client.toml", s -> { int l = fx(s); return List.of(
          cheapTrue(p("blocks.bunting.fast_buntings"), l, 0),
          on(p("tweaks.mob_head_shaders"), l, 1)); }),
      e("pneumaticcraft", "PneumaticCraft", Feature.EFFECTS, "pneumaticcraft-client.toml", s -> { int l = fx(s); return List.of(
          share(p("armor.block_tracker_max_time_per_tick"), l, 10, 0.5, 0.7, 1.0),
          on(p("general.pressure_chamber_particles"), l, 1),
          on(p("general.tube_module_redstone_particles"), l, 2)); }),
      e("ae2", "Applied Energistics 2", Feature.EFFECTS, "ae2-client.toml", s -> List.of(
          on(p("client.enableEffects"), fx(s), 1))),
      e("advanced_ae", "Advanced AE", Feature.EFFECTS, "advanced_ae-client.toml", s -> List.of(
          on(p("quantum computer.enableEffects"), fx(s), 1))),
      e("quark", "Quark", Feature.EFFECTS, "quark-common.toml", s -> List.of(
          on("world.blossom_trees.Drop Leaf Particles", fx(s), 1))),
      e("zombieawareness", "Zombie Awareness", Feature.EFFECTS, "zombieawareness/ClientConfig.toml", s -> List.of(
          on(p("general.client_renderBlood"), fx(s), 1))),
      e("createpropulsion", "Create Propulsion", Feature.EFFECTS, "createpropulsion-common.toml", s -> { int l = fx(s); return List.of(
          share(p("thruster.clientParticlesPerTick"), l, 4, 0.5, 0.75, 1.0),
          share(p("solidFuelThruster.solidFuelThrusterParticleCountMultiplier"), l, 0.35, 0.5, 0.75, 1.0)); }),
      // falling leaves and snow from leaf blocks: fewer and shorter-lived on the low levels, never none
      e("fallingleaves", "Falling Leaves", Feature.EFFECTS, "fallingleaves-client.toml", s -> { int l = fx(s); return List.of(
          share("leaf_settings.leafSpawnRate", l, 10, 0.4, 0.6, 0.8),
          share("leaf_settings.coniferLeafSpawnRate", l, 2, 0.4, 0.6, 0.8),
          share("leaf_settings.leafLifespan", l, 200, 0.6, 0.8, 1.0),
          share("snow.snowSpawnRate", l, 10, 0.4, 0.6, 0.8)); }),
      // Particular: its "spawnChance" values are one-in-N (higher = fewer), so their shares are above 1
      e("particular", "Particular", Feature.EFFECTS, "particular-common.toml", s -> { int l = fx(s); return List.of(
          share("general.advancedSettings.fallingLeavesSettings.spawnChance", l, 60, 2.5, 1.6, 1.25),
          share("general.advancedSettings.leafSnowSettings.spawnChance", l, 30, 2.5, 1.6, 1.25),
          share("general.advancedSettings.caveDustSettings.spawnChance", l, 700, 2.0, 1.5, 1.2),
          share("general.advancedSettings.cascadeSettings.foamDensity", l, 1.0, 0.4, 0.6, 0.8),
          share("general.advancedSettings.cascadeSettings.mistDensity", l, 1.0, 0.4, 0.6, 0.8),
          share("general.advancedSettings.emberSettings.emberAmount", l, 1.0, 0.5, 0.75, 1.0),
          share("general.advancedSettings.pollenAndSporeSettings.pollenFrequency", l, 0.05, 0.5, 0.75, 1.0),
          share("general.advancedSettings.pollenAndSporeSettings.sporeFrequency", l, 0.03, 0.5, 0.75, 1.0)); }),
      // Dynamic Surroundings: how far out block and mob effects show, and waterfall mist (the splash stays)
      e("dsurround", "Dynamic Surroundings", Feature.EFFECTS, "dsurround/dsurround.json", s -> { int l = fx(s); return List.of(
          share("blockEffects.blockEffectRange", l, 40, 0.6, 0.8, 1.0),
          share("entityEffects.entityEffectRange", l, 32, 0.6, 0.8, 1.0),
          on("waterfallOptions.enableMist", l, 1)); })
  );

  // ------------------------------------------------------------------ state

  /** False when this launch took over an older Auto's state: values in the configs may then be Auto's own. */
  static volatile boolean firstSightTrusted = true;
  /** Which entries were in charge at the last apply (entry key -> in charge). */
  private static final Map<String, Boolean> inCharge = new ConcurrentHashMap<>();
  private static volatile Rules lastRules = Rules.EMPTY;

  /** Called when an older Auto's state was taken over: its values in the configs are not the pack's own. */
  public static void oldAutoFound(Path configDir) {
    if (!Files.exists(configDir.resolve(DIR).resolve(Records.FILE))) firstSightTrusted = false;
  }

  /** Test hook: back to a fresh start (a new game). */
  static void reset() { firstSightTrusted = true; inCharge.clear(); lastRules = Rules.EMPTY; }

  // ------------------------------------------------------------------ applying

  /** Writes every installed mod's settings. Returns the names of the files that changed. */
  public static List<String> applyAll(GfxSettings s, Path configDir, List<String> problems) {
    return apply(s, configDir, problems, null);
  }

  /**
   * The same at the start of the game, before the mods read their files. From here on the mods know only the values
   * written now, so what Auto wrote in earlier sessions is forgotten: such a value can only come from the player.
   */
  public static List<String> applyAtLaunch(GfxSettings s, Path configDir, List<String> problems) {
    return apply(s, configDir, problems, null, true);
  }

  /** The same for some settings only (entry, setting path); null = all of them, and the report is rewritten. */
  public static List<String> apply(GfxSettings s, Path configDir, List<String> problems, BiPredicate<Entry, String> only) {
    return apply(s, configDir, problems, only, false);
  }

  /**
   * Values Auto picks for the PC (Distant Horizons' distance, detail and threads) that hold something Auto did not
   * write: the player set them in the mod's own menu. GfxSettings name -> the player's value.
   * Only for a config folder Auto wrote to before in this game: in a fresh one from a modpack every value differs.
   * A file that is not the one Auto wrote to any more is left out (see {@link #fileStamps}).
   */
  static Map<String, String> playerChanges(GfxSettings s, Path configDir, Map<String, String> stamps) {
    Map<String, String> found = new LinkedHashMap<>();
    Path base = configDir.toAbsolutePath().normalize(), dir = configDir.resolve(DIR);
    Rules rules = Rules.load(dir);
    Records rec = Records.load(dir);
    for (Entry e : ALL) {
      try {
        if (!installed(e, rules) || !rules.inChargeOf(e)) continue;
        List<Setting> own = e.settings().apply(s);
        if (own.stream().noneMatch(w -> w.want() instanceof Fixed)) continue;
        for (String file : e.file().split("\\|")) {
          Doc doc = ConfigEdit.load(base.resolve(file), e.fmt());
          if (doc == null || !stamp(doc).equals(stamps.get(file))) continue;
          for (Setting w : rules.adjust(e, file, own, s)) {
            if (!(w.want() instanceof Fixed f) || f.key() == null) continue;
            String cur = doc.value(w.path()), at = file + " | " + w.path();
            String[] r = rec.get(at);
            if (cur != null && r != null && r[1] != null && !rec.wroteBefore(at, cur)) found.put(f.key(), unquote(cur));
          }
        }
      } catch (Exception ex) { FpsTuner.LOG.warn("Could not look for your own values of {}: {}", e.name(), ex.toString()); }
    }
    return found;
  }

  /**
   * For each file with values Auto picks for the PC: the format number the mod wrote into it. When Distant Horizons
   * finds an older number (after an update) or no file, it writes a new one with its own defaults; those are not the
   * player's choice, and the number tells.
   */
  static Map<String, String> fileStamps(Path configDir) {
    Map<String, String> out = new java.util.TreeMap<>();
    Rules rules = Rules.load(configDir.resolve(DIR));
    GfxSettings any = new GfxSettings();
    for (Entry e : ALL) {
      try {
        if (!installed(e, rules) || e.settings().apply(any).stream().noneMatch(w -> w.want() instanceof Fixed f && f.key() != null)) continue;
        for (String file : e.file().split("\\|")) out.put(file, stamp(ConfigEdit.load(configDir.resolve(file), e.fmt())));
      } catch (Exception ex) { FpsTuner.LOG.debug("No format number for {}: {}", e.name(), ex.toString()); }
    }
    return out;
  }

  private static String stamp(Doc doc) {
    if (doc == null) return "none";
    String v = doc.value("_version");
    return v == null ? "any" : unquote(v);
  }

  private static List<String> apply(GfxSettings s, Path configDir, List<String> problems, BiPredicate<Entry, String> only, boolean launch) {
    Path dir = configDir.resolve(DIR);
    Rules rules = Rules.load(dir);
    lastRules = rules;
    problems.addAll(rules.problems);
    Records rec = Records.load(dir);
    Report report = new Report();
    List<String> changed = new ArrayList<>();
    List<Entry> entries = new ArrayList<>(ALL);
    entries.addAll(rules.custom());
    for (Entry e : entries) {
      // one mod's odd config (or a modpack's rule) never stops the others, and never the game
      try { applyEntry(e, s, configDir, rules, rec, report, changed, problems, only, launch); }
      catch (Exception ex) { problems.add(e.name() + ": " + ex); }
    }
    rec.save(dir);
    if (only == null) report.save(dir, rules);
    return changed;
  }

  private static void applyEntry(Entry e, GfxSettings s, Path configDir, Rules rules, Records rec, Report report,
                                 List<String> changed, List<String> problems, BiPredicate<Entry, String> only, boolean launch) {
    {
      if (!installed(e, rules)) return;
      if (!rules.inChargeOf(e)) {
        inCharge.put(e.key(), false);
        report.leftAlone(e, "rules.txt names other mods for " + e.feature().word);
        return;
      }
      Path base = configDir.toAbsolutePath().normalize();
      for (String file : e.file().split("\\|")) {
        Path target = base.resolve(file).normalize();
        if (!target.startsWith(base)) { problems.add(file + " is not inside the config folder, left alone"); continue; }
        Doc doc = ConfigEdit.load(target, e.fmt());
        if (doc == null) continue;
        List<Setting> wants = rules.adjust(e, file, e.settings().apply(s), s);
        Map<String, String> pack = new HashMap<>();
        for (Setting w : wants) {
          String cur = doc.value(w.path());
          if (cur != null) pack.put(w.path(), packValue(rec, rules, file + " | " + w.path(), cur, w.want()));
        }
        String off = notInCharge(e, doc, pack);
        inCharge.put(e.key(), off == null);
        if (off != null) { report.leftAlone(e, off); continue; }
        report.entry(e, file);
        List<Change> changes = new ArrayList<>();
        for (Setting w : wants) {
          String raw = doc.raw(w.path());
          if (raw == null) {
            if (doc.twice(w.path())) report.note(w.path(), "in the file more than once: left alone");
            continue;
          }
          String comment = doc.comment(w.path());
          String pv = pack.get(w.path());
          Object v = fit(resolve(w.want(), pv), comment);
          String lit = v == null ? null : ConfigEdit.literal(raw, v);
          report.setting(w, unquote(raw), pv, lit == null ? null : unquote(lit), comment);
          if (lit == null) continue;
          if (only != null && !only.test(e, w.path())) continue;
          // during a session the mod may still hold what was in the file, and save it back later: not the player's doing
          if (!launch && w.want() instanceof Fixed) rec.seen(file + " | " + w.path(), unquote(raw), unquote(lit));
          rec.written(file + " | " + w.path(), unquote(lit));
          if (launch) rec.forgetEarlier(file + " | " + w.path());
          changes.add(ConfigEdit.set(w.path(), v));
        }
        if (ConfigEdit.apply(doc.file, e.fmt(), changes, problems)) changed.add(file);
      }
    }
  }

  /** Does Distant Horizons turn the game's own clouds off when a world opens? (no file yet: its default, yes) */
  static boolean dhTurnsCloudsOff(Path configDir) {
    if (!Mods.distantHorizons()) return false;
    Path file = configDir.resolve("DistantHorizons.toml");
    if (!Files.exists(file)) return true;
    Doc doc = ConfigEdit.load(file, Fmt.TOML);
    return doc != null && "true".equalsIgnoreCase(doc.value(p("client.advanced.graphics.overrideVanillaGraphicsSettings")));
  }

  static boolean installed(Entry e, Rules rules) {
    if (e.mods().isEmpty()) return true; // a modpack's own line: the file being there is enough
    for (String id : e.mods().split("\\|")) if (Mods.has(id) && !rules.skipMods.contains(id.toLowerCase(Locale.ROOT))) return true;
    return false;
  }

  /** The pack's own value of a setting Auto writes, or null when it is not known (then the mod's usual value counts). */
  static String packValue(Records rec, Rules rules, String key, String cur, Want w) {
    if (!rules.usePackValues || w instanceof Fixed) return null;
    String[] r = rec.get(key);
    if (r == null) {
      String p = firstSightTrusted && !autoWritten(w, cur) ? cur : null;
      rec.put(key, p, null);
      return p;
    }
    // changed without Auto: a modpack update, or the player in the mod's menu. A value Auto wrote earlier is not
    // such a change (a mod saved back what it read before Auto's last write): Auto writes the right value again.
    if (r[1] != null && !same(r[1], cur) && cur != null && !rec.wroteBefore(key, cur)) {
      // the mod holds this value itself, so nothing older can come back from it: an on/off switch the player turns
      // off and later on again is their choice both times
      rec.accept(key, cur);
      return cur;
    }
    return r[0];
  }

  /** Does this value look like one Auto writes at a lower level (from a config saved while Auto was running)? */
  static boolean autoWritten(Want w, String cur) {
    // only numbers: an on/off or a named mode that matches a lower level is far more often the pack's own choice
    // (a pack that turned an effect off), and keeping it is always the cheaper, safe side
    if (cur == null || num(unquote(cur)) == null) return false;
    if (w instanceof Steps st && st.cap()) {
      Object[] v = st.steps();
      Object full = v[v.length - 1];
      for (int i = 0; i < v.length - 1; i++) if (v[i] != PACK && !same(v[i], String.valueOf(full)) && same(v[i], cur)) return true;
    }
    if (w instanceof Share sh && sh.ladder() != null) {
      // the mod's own usual value is the pack's (a small count such as 2 can round to the same number as a lower level)
      if (same(sh.usual(), unquote(cur))) return false;
      for (double f : sh.ladder()) if (Math.abs(f - 1) > 1e-9 && same(sh.usual() * f, cur)) return true;
    }
    return false;
  }

  /** Null when the mod draws this; else why it is left alone (its own switch for it is off in the pack). */
  private static String notInCharge(Entry e, Doc doc, Map<String, String> pack) {
    if (e.master() == null) return null;
    boolean seen = false;
    for (String path : e.master().paths()) {
      String v = pack.containsKey(path) ? pack.get(path) : doc.value(path);
      if (v == null) continue; // not in this version of the mod, or not known: counts as on
      seen = true;
      if (e.master().on().apply(v)) return null;
    }
    return seen ? "switched off in its own config (" + String.join(", ", e.master().paths()).replace("|?", " or ") + ")" : null;
  }

  /** The value to write for this setting, given the pack's own value (null = not known). Null = leave it. */
  static Object resolve(Want w, String pack) {
    if (w instanceof Fixed f) return f.value();
    if (w instanceof Capped c) {
      if (pack == null) return c.value();
      if (c.top()) return pack;
      Double p = num(pack), v = num(String.valueOf(c.value()));
      return p == null || v == null ? c.value() : (Object) Math.min(v, p);
    }
    if (w instanceof Share sh) {
      Double p = pack == null ? null : num(pack);
      if (p != null && sh.factor() == 1.0) return pack;
      double base = p != null ? p : sh.usual();
      double v = base * sh.factor();
      // (a whole-number count never drops to nothing: ConfigEdit.literal writes at least 1 for it; a multiplier
      // such as 1.0 is scaled like any other value)
      return v;
    }
    Steps st = (Steps) w;
    Object[] v = st.steps();
    Object want = v[Math.min(st.level(), v.length - 1)];
    if (want == PACK) return pack;
    if (st.level() >= v.length - 1) return st.cap() && pack != null ? pack : want;
    if (pack == null || !st.cap()) return want;
    return capTo(want, pack, v);
  }

  /** The wanted value, but never past the pack's own value (in the direction that costs frame rate). */
  private static Object capTo(Object want, String pack, Object[] steps) {
    Object low = steps[0], full = steps[steps.length - 1];
    if (want instanceof Boolean b) {
      Boolean p = bool(pack);
      if (p == null || !(full instanceof Boolean f) || f.equals(low)) return want;
      return b.equals(f) ? p : want; // the costly side: only if the pack has it too
    }
    if (want instanceof Number n) {
      Double p = num(pack), a = num(String.valueOf(low)), z = num(String.valueOf(full));
      if (p == null || a == null || z == null || a.equals(z)) return want;
      return z > a ? Math.min(n.doubleValue(), p) : Math.max(n.doubleValue(), p);
    }
    // a named value: the pack's own when it is lower on this list
    List<String> order = new ArrayList<>();
    for (Object o : steps) {
      String t = String.valueOf(o);
      if (order.stream().noneMatch(t::equalsIgnoreCase)) order.add(t);
    }
    int iw = indexOf(order, String.valueOf(want)), ip = indexOf(order, pack);
    return ip >= 0 && iw >= 0 && ip < iw ? pack : want;
  }

  /** Keeps a value inside what the mod's own comment allows (its range, its list of values). Null = not allowed. */
  static Object fit(Object v, String comment) {
    if (v == null) return null;
    double[] r = ConfigEdit.range(comment);
    if (r != null && !(v instanceof Boolean)) {
      Double d = v instanceof Number n ? (Double) n.doubleValue() : num(String.valueOf(v));
      if (d != null) {
        double c = Math.max(r[0], Math.min(r[1], d));
        if (c != d) return c;
      }
    }
    List<String> ok = ConfigEdit.allowed(comment);
    if (ok != null && !(v instanceof Number) && !(v instanceof Boolean) && num(String.valueOf(v)) == null) {
      String sv = String.valueOf(v);
      for (String a : ok) if (a.equalsIgnoreCase(sv)) return a;
      return null;
    }
    return v;
  }

  // ------------------------------------------------------------------ small value helpers

  static Double num(String s) {
    if (s == null) return null;
    try { return Double.parseDouble(s.trim().replace("_", "")); } catch (NumberFormatException e) { return null; }
  }

  static Boolean bool(String s) {
    if (s == null) return null;
    String t = s.trim();
    return t.equalsIgnoreCase("true") ? Boolean.TRUE : t.equalsIgnoreCase("false") ? Boolean.FALSE : null;
  }

  /** The same value, whatever way the file writes it (1 and 1.0, FAST and fast). */
  static boolean same(Object a, String b) {
    if (a == null || b == null) return a == null && b == null;
    Double x = a instanceof Number n ? (Double) n.doubleValue() : num(String.valueOf(a)), y = num(b);
    if (x != null && y != null) {
      if (Math.abs(x - y) <= 1e-6 * Math.max(1, Math.abs(x))) return true;
      return b.trim().matches("[-+]?\\d+") && Math.round(x) == Math.round(y);
    }
    return String.valueOf(a).trim().equalsIgnoreCase(b.trim());
  }

  private static int indexOf(List<String> list, String v) {
    for (int i = 0; i < list.size(); i++) if (list.get(i).equalsIgnoreCase(v)) return i;
    return -1;
  }

  static String unquote(String s) {
    String t = s.trim();
    return t.length() >= 2 && (t.startsWith("\"") && t.endsWith("\"") || t.startsWith("'") && t.endsWith("'")) ? t.substring(1, t.length() - 1) : t;
  }

  static String show(Object v) {
    if (v == null) return "-";
    if (v instanceof Double d) {
      if (d.isInfinite()) return d > 0 ? "any" : "any";
      if (d == Math.rint(d) && Math.abs(d) < 1e12) return Long.toString(Math.round(d));
      return java.math.BigDecimal.valueOf(d).round(new java.math.MathContext(4)).stripTrailingZeros().toPlainString();
    }
    return String.valueOf(v);
  }

  // ------------------------------------------------------------------ what is installed, for the screens and the tuner

  /** Is a mod of this kind installed and in charge? (Tuning steps for a kind with none are skipped.) */
  public static boolean has(Feature f) {
    Rules rules = lastRules;
    for (Entry e : ALL) if (e.feature() == f && installed(e, rules) && rules.inChargeOf(e) && inCharge.getOrDefault(e.key(), true)) return true;
    for (Entry e : rules.custom()) if (e.feature() == f) return true;
    return false;
  }

  /** Installed mods of this kind that are in charge, by name, in table order. */
  public static List<String> names(Feature f) {
    Rules rules = lastRules;
    Set<String> n = new LinkedHashSet<>();
    for (Entry e : ALL) if (e.feature() == f && installed(e, rules) && rules.inChargeOf(e) && inCharge.getOrDefault(e.key(), true)) n.add(e.name());
    return new ArrayList<>(n);
  }

  /** Can this tuning step change anything in this game? (Steps for mods that are not installed are skipped.) */
  public static boolean stepAvailable(String step) {
    return switch (step) {
      case "shaders" -> Mods.iris();
      case "dh", "dhQuality", "dhShade", "dhThreads" -> has(Feature.FAR_TERRAIN);
      case "leaves" -> has(Feature.RENDERER);
      case "rain" -> has(Feature.WEATHER);
      case "sea" -> has(Feature.SEA);
      case "effects" -> has(Feature.EFFECTS) || has(Feature.OTHER);
      case "sound" -> has(Feature.SOUND);
      case "lights" -> has(Feature.LIGHTS);
      case "models" -> has(Feature.MODELS);
      default -> true; // the game's own settings
    };
  }

  /** "Changes to Distant Horizons, Sodium and 3 more finish after a restart.", or "" without other mods. */
  public static String restartNote() {
    Set<String> n = new LinkedHashSet<>();
    for (Feature f : Feature.values()) n.addAll(names(f));
    return n.isEmpty() ? "" : "Changes to " + shortList(new ArrayList<>(n)) + " finish after a restart.";
  }

  /** Summary lines for the installed mods (the game's own settings and shaders are listed by GfxSettings). */
  public static List<String> summary(GfxSettings s) {
    List<String> out = new ArrayList<>();
    for (Feature f : Feature.values()) {
      List<String> names = names(f);
      if (names.isEmpty() && !(f == Feature.OTHER && !lastRules.custom().isEmpty())) continue;
      String level = new String[]{"light", "reduced", "high", "full"}[f.level(s)];
      String text = switch (f) {
        case RENDERER -> "Leaves and rain " + s.sodiumDetail.toLowerCase(Locale.ROOT);
        case FAR_TERRAIN -> "Far terrain " + s.dhRadius + " chunks (~" + (s.dhRadius * 16) + " blocks), detail "
            + s.dhVertical.toLowerCase(Locale.ROOT).replace('_', ' ') + "/" + s.dhHorizontal.toLowerCase(Locale.ROOT).replace('_', ' ')
            + ", " + s.dhThreads + " thread" + (s.dhThreads == 1 ? "" : "s") + (s.dhExtras >= 2 ? "" : s.dhExtras == 1 ? ", no ambient shading" : ", plainest drawing");
        case CLOUDS -> "Mod clouds " + s.clouds.toLowerCase(Locale.ROOT);
        case WEATHER -> "Weather particles " + Math.round(s.weatherParticles * 100) + "%";
        case LIGHTS -> "Dynamic lights " + s.dynLights;
        case MODELS -> "Animated models in full detail to " + s.emfLod + " blocks";
        case EFFECTS -> "Extra effects " + level;
        case SOUND -> s.soundPhysics ? "Sound Physics " + s.soundRays + " rays" : "Sound Physics off";
        case SEA -> "Sea " + new String[]{"plain", "waves nearby", "balanced", "waves to the horizon"}[f.level(s)]
            + (s.foliageSway ? "" : ", plants still");
        case OTHER -> "Modpack settings " + level;
      };
      out.add(text + (names.isEmpty() ? "" : " (" + shortList(names) + ")"));
    }
    return out;
  }

  static String shortList(List<String> names) {
    if (names.size() <= 3) return String.join(", ", names);
    return String.join(", ", names.subList(0, 2)) + " and " + (names.size() - 2) + " more";
  }

  // ------------------------------------------------------------------ the modpack's rules (rules.txt)

  static final class Rules {
    static final String FILE = "rules.txt";
    static final Rules EMPTY = new Rules();

    boolean usePackValues = true;
    final Set<String> skipMods = new HashSet<>();
    final Set<String> skipSettings = new HashSet<>(); // "file | setting"
    /** values: {file, setting, level word or null, v0, v1, v2, v3} */
    final List<Object[]> values = new ArrayList<>();
    final Map<Feature, Set<String>> inChargeMods = new EnumMap<>(Feature.class);
    final List<String> problems = new ArrayList<>();
    private List<Entry> custom;

    static Rules load(Path dir) {
      Path file = dir.resolve(FILE);
      Rules r = new Rules();
      try {
        if (!Files.exists(file)) {
          Files.createDirectories(dir);
          Files.writeString(file, DEFAULT_RULES, StandardCharsets.UTF_8);
          return r;
        }
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 0; i < lines.size(); i++) r.parse(lines.get(i).trim(), i + 1);
      } catch (Exception e) {
        r.problems.add("rules.txt: " + e.getMessage());
      }
      return r;
    }

    private void parse(String line, int n) {
      if (line.isEmpty() || line.startsWith("#")) return;
      int colon = line.indexOf(':');
      if (colon < 0) { problems.add("rules.txt line " + n + " not understood"); return; }
      String word = line.substring(0, colon).trim().toLowerCase(Locale.ROOT), rest = line.substring(colon + 1).trim();
      String[] parts = rest.split("\\|");
      for (int i = 0; i < parts.length; i++) parts[i] = parts[i].trim();
      switch (word) {
        case "pack-values" -> usePackValues = !(rest.equalsIgnoreCase("ignore") || rest.equalsIgnoreCase("off") || rest.equalsIgnoreCase("false"));
        case "skip" -> {
          if (parts.length >= 2) skipSettings.add(parts[0] + " | " + parts[1]);
          else skipMods.add(rest.toLowerCase(Locale.ROOT));
        }
        case "values" -> {
          if (parts.length < 3) { problems.add("rules.txt line " + n + ": values needs file | setting | values"); return; }
          String bad = badFile(parts[0]);
          if (bad != null) { problems.add("rules.txt line " + n + ": " + bad); return; }
          String[] vs = parts[2].split(",");
          if (vs.length != 1 && vs.length != 4) { problems.add("rules.txt line " + n + ": give 4 values (light, reduced, high, full) or 1"); return; }
          Object[] row = new Object[7];
          row[0] = parts[0];
          row[1] = parts[1];
          row[2] = parts.length >= 4 && !parts[3].isEmpty() ? parts[3] : null;
          if (row[2] != null && Feature.byWord((String) row[2]) == null) { problems.add("rules.txt line " + n + ": unknown level " + row[2]); return; }
          for (int i = 0; i < 4; i++) row[3 + i] = parseValue(vs[vs.length == 1 ? 0 : i]);
          values.add(row);
        }
        case "in-charge" -> {
          Feature f = parts.length >= 2 ? Feature.byWord(parts[0]) : null;
          if (f == null) { problems.add("rules.txt line " + n + ": in-charge needs a kind (clouds, weather, lights...) | mod ids"); return; }
          Set<String> ids = new HashSet<>();
          for (String id : parts[1].split(",")) if (!id.isBlank()) ids.add(id.trim().toLowerCase(Locale.ROOT));
          inChargeMods.put(f, ids);
        }
        default -> problems.add("rules.txt line " + n + ": unknown word " + word);
      }
    }

    /** Why a values line's file can't be used, or null: only config files inside the config folder may be changed. */
    static String badFile(String file) {
      String n = file.replace('\\', '/');
      if (n.isEmpty()) return "values needs a file name";
      boolean outside = n.startsWith("/") || n.startsWith("~") || n.matches("^[A-Za-z]:.*");
      for (String part : n.split("/")) if (part.equals("..")) outside = true;
      if (outside) return file + " is not inside the config folder, left alone";
      String l = n.toLowerCase(Locale.ROOT);
      if (!(l.endsWith(".toml") || l.endsWith(".json") || l.endsWith(".json5") || l.endsWith(".properties")))
        return file + ": only .toml, .json, .json5 and .properties files can be changed, left alone";
      return null;
    }

    static Object parseValue(String raw) {
      String v = unquote(raw.trim());
      if (v.equalsIgnoreCase("pack")) return PACK;
      Boolean b = bool(v);
      if (b != null) return b;
      Double d = num(v);
      if (d != null) return d;
      return v;
    }

    boolean inChargeOf(Entry e) {
      Set<String> ids = inChargeMods.get(e.feature());
      if (ids == null || e.mods().isEmpty()) return true;
      for (String id : e.mods().split("\\|")) if (ids.contains(id.toLowerCase(Locale.ROOT))) return true;
      return false;
    }

    private static boolean pathMatches(String rulePath, String settingPath) {
      if (rulePath.equals(settingPath)) return true;
      for (String alt : settingPath.split("\\|")) if ((alt.startsWith("?") ? alt.substring(1) : alt).equals(rulePath)) return true;
      return false;
    }

    /** The table's settings for one file, with the modpack's skips and values applied. */
    List<Setting> adjust(Entry e, String file, List<Setting> settings, GfxSettings s) {
      if (skipSettings.isEmpty() && values.isEmpty()) return settings;
      List<Setting> out = new ArrayList<>();
      for (Setting w : settings) {
        boolean skip = false;
        for (String k : skipSettings) {
          int bar = k.indexOf(" | ");
          if (k.substring(0, bar).equals(file) && pathMatches(k.substring(bar + 3), w.path())) skip = true;
        }
        if (skip) continue;
        Setting replaced = w;
        for (Object[] row : values) {
          if (row[0].equals(file) && pathMatches((String) row[1], w.path())) {
            Feature f = row[2] == null ? e.feature() : Feature.byWord((String) row[2]);
            replaced = new Setting(w.path(), new Steps(f.level(s), new Object[]{row[3], row[4], row[5], row[6]}, false));
          }
        }
        out.add(replaced);
      }
      return out;
    }

    /** Settings the modpack added for mods Auto does not know (any values line that is not in the table). */
    List<Entry> custom() {
      if (custom != null) return custom;
      Set<String> known = new HashSet<>();
      GfxSettings probe = new GfxSettings();
      for (Entry e : ALL) for (String file : e.file().split("\\|")) for (Setting w : e.settings().apply(probe))
        for (String alt : w.path().split("\\|")) known.add(file + " | " + (alt.startsWith("?") ? alt.substring(1) : alt));
      List<Entry> out = new ArrayList<>();
      for (Object[] row : values) {
        String file = (String) row[0], path = (String) row[1];
        if (known.contains(file + " | " + path)) continue;
        Feature f = row[2] == null ? Feature.EFFECTS : Feature.byWord((String) row[2]);
        Object[] steps = {row[3], row[4], row[5], row[6]};
        out.add(new Entry("", "rules.txt", f, file, ConfigEdit.fmtOf(file),
            s -> List.of(new Setting(path, new Steps(f.level(s), steps, false))), null));
      }
      return custom = out;
    }
  }

  static final String DEFAULT_RULES = """
      # Auto Settings Adjuster: rules for this game or modpack
      #
      # Auto tunes the costly settings of the mods it knows. what-auto-changes.txt, next to this file, lists every
      # setting it changes in this game, with its value on each level. Lines here change that. Lines starting
      # with # are notes and do nothing. Changes here take effect at the next launch.
      #
      # The pack's own values
      #   The value a setting has in a mod's config before Auto first changes it counts as the pack's own value
      #   (kept in pack-values.txt). On the highest level Auto writes that value back, below it Auto never goes past
      #   it, and something your config switched off stays off. Change a setting in a mod's config, or in its menu,
      #   and Auto takes the new value as the pack's own. Ship this whole folder with your modpack.
      #
      # Never change one mod (its mod id):
      #   skip: tacz
      #
      # Never change one setting (the file in the config folder | the setting, sections joined with dots):
      #   skip: createbigcannons-client.toml | client.bigCannonBlast.showExtraSmoke
      #
      # Your own values for a setting, for the levels light, reduced, high, full ("pack" = the pack's own value):
      #   values: particle_core_config.toml | maxParticlesPerSheet | 2048, 4096, 8192, pack
      #
      # The same for a setting of a mod Auto does not know. It follows the effects level unless you name another:
      # effects, weather, clouds, lights, models, sound, sea, terrain or leaves.
      #   values: mymod-client.toml | rendering.particleCount | 10, 20, 40, pack
      #   values: mymod-client.toml | rendering.cloudQuality | LOW, MEDIUM, HIGH, pack | clouds
      #
      # Only these mods' settings for one kind of thing (the other mods' settings for it stay as they are):
      #   in-charge: clouds | simpleclouds
      #
      # Ignore the pack's own values and use Auto's (Auto's highest values then count as the full level):
      #   pack-values: ignore
      """;

  // ------------------------------------------------------------------ the pack's own values (pack-values.txt)

  static final class Records {
    static final String FILE = "pack-values.txt";
    private final Map<String, String[]> map = new LinkedHashMap<>();
    private boolean dirty;

    String[] get(String key) { return map.get(key); }

    /** [pack's own, last written by Auto, earlier values written by Auto (" ; " between them, newest first) or null]. */
    void put(String key, String pack, String written) {
      String[] old = map.get(key);
      put(key, pack, written, old == null ? null : old[2]);
    }

    private void put(String key, String pack, String written, String earlier) {
      String[] old = map.get(key);
      if (old != null && java.util.Objects.equals(old[0], pack) && java.util.Objects.equals(old[1], written)
          && java.util.Objects.equals(old[2], earlier)) return;
      map.put(key, new String[]{pack, written, earlier});
      dirty = true;
    }

    /** A new own value (of the pack, or set by the player), with nothing Auto wrote before it left to remember. */
    void accept(String key, String cur) { put(key, cur, cur, null); }

    /** The value in the file just before Auto writes another one over it. */
    void seen(String key, String cur, String w) {
      if (cur == null || same(cur, w) || wroteBefore(key, cur)) return;
      String[] r = map.get(key);
      if (r == null) r = new String[3];
      put(key, r[0], r[1], r[2] == null ? cur : cur + " ; " + r[2]);
    }

    void forgetEarlier(String key) {
      String[] r = map.get(key);
      if (r != null && r[2] != null) put(key, r[0], r[1], null);
    }

    void written(String key, String w) {
      String[] r = map.get(key);
      if (r == null) { put(key, null, w, null); return; }
      if (r[1] == null || same(r[1], w)) { put(key, r[0], w, r[2]); return; }
      // keep the last few values Auto wrote (or wrote over): a mod that read its config before Auto changed it can save
      // that older value back later (Sodium when its menu is used), and that must not count as the pack changing the setting
      List<String> e = new ArrayList<>();
      e.add(r[1]);
      if (r[2] != null) for (String v : r[2].split(" ; ")) if (!same(v, r[1]) && !same(v, w) && e.size() < 4) e.add(v);
      put(key, r[0], w, String.join(" ; ", e));
    }

    /** Is this a value Auto wrote before (the last one or an earlier one)? */
    boolean wroteBefore(String key, String v) {
      String[] r = map.get(key);
      if (r == null || v == null) return false;
      if (r[1] != null && same(r[1], v)) return true;
      if (r[2] != null) for (String x : r[2].split(" ; ")) if (same(x, v)) return true;
      return false;
    }

    static Records load(Path dir) {
      Records r = new Records();
      Path file = dir.resolve(FILE);
      try {
        if (Files.exists(file)) for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
          if (line.isBlank() || line.startsWith("#")) continue;
          String[] p = line.split(" \\| ", -1);
          if (p.length != 4 && p.length != 5) continue;
          r.map.put(p[0].trim() + " | " + p[1].trim(), new String[]{known(p[2]), known(p[3]), p.length == 5 ? known(p[4]) : null});
        }
      } catch (Exception ignored) {}
      return r;
    }

    private static String known(String v) { String t = v.trim(); return t.equals("?") ? null : t; }

    void save(Path dir) {
      if (!dirty) return;
      List<String> out = new ArrayList<>();
      out.add("# Auto Settings Adjuster: each setting's own value in this game or modpack (before Auto changed it),");
      out.add("# and the last value Auto wrote. Keep this file with your modpack's config. Remove a line and Auto reads");
      out.add("# that setting's value in the mod's config as the pack's own again. ? = not known (the mod's usual value counts).");
      out.add("# file | setting | pack's own value | last written by Auto [| earlier values written by Auto]");
      for (Map.Entry<String, String[]> e : map.entrySet()) {
        String[] v = e.getValue();
        out.add(e.getKey() + " | " + (v[0] == null ? "?" : v[0]) + " | " + (v[1] == null ? "?" : v[1]) + (v[2] == null ? "" : " | " + v[2]));
      }
      try {
        Files.createDirectories(dir);
        ConfigEdit.writeAtomic(dir.resolve(FILE), String.join(System.lineSeparator(), out) + System.lineSeparator());
        dirty = false;
      } catch (Exception e) {
        FpsTuner.LOG.warn("Could not save {}: {}", FILE, e.toString());
      }
    }
  }

  // ------------------------------------------------------------------ what-auto-changes.txt

  static final class Report {
    static final String FILE = "what-auto-changes.txt";
    private final StringBuilder used = new StringBuilder(), left = new StringBuilder();

    void entry(Entry e, String file) {
      used.append('\n').append(e.name()).append(" - ").append(e.feature().label.toLowerCase(Locale.ROOT))
          .append(" - ").append(file).append('\n');
    }

    void note(String path, String text) { used.append("  ").append(path.split("\\|")[0]).append(": ").append(text).append('\n'); }

    void setting(Setting w, String before, String pack, String now, String comment) {
      StringBuilder l = new StringBuilder("  ").append(w.path().split("\\|")[0].replaceFirst("^\\?", ""));
      l.append(" = ").append(now == null ? "left as it is (" + before + ")" : now);
      l.append("   [pack's own: ").append(pack == null ? (w.want() instanceof Fixed ? "-" : "not known") : pack).append("]");
      l.append("   ").append(levels(w.want(), pack, before, comment));
      double[] r = ConfigEdit.range(comment);
      if (r != null && Math.abs(r[0]) < 1e9 && Math.abs(r[1]) < 1e9) l.append("   (the mod allows ").append(show(r[0])).append(" to ").append(show(r[1])).append(")");
      else if (r != null && Math.abs(r[0]) < 1e9) l.append("   (the mod allows ").append(show(r[0])).append(" or more)");
      used.append(l).append('\n');
    }

    /** Each level's value as Auto would write it: inside the mod's range, and whole for a whole-number setting. */
    private static String levels(Want w, String pack, String before, String comment) {
      if (w instanceof Fixed) return "picked for this PC";
      if (w instanceof Capped c) return c.top() ? "picked for this PC (the pack's own on the highest level)" : "picked for this PC, never past the pack's own";
      if (w instanceof Share sh && sh.ladder() == null) return Math.round(sh.factor() * 100) + "% of the pack's own";
      boolean whole = before != null && unquote(before).equals(before.trim()) && before.trim().matches("[-+]?\\d[\\d_]*");
      List<String> v = new ArrayList<>();
      for (int i = 0; i < 4; i++) {
        Want at = w instanceof Steps st ? new Steps(i, st.steps(), st.cap())
            : new Share(i >= 3 ? 1.0 : ((Share) w).ladder()[i], ((Share) w).usual(), ((Share) w).ladder());
        Object val = resolve(at, pack);
        Object fitted = fit(val, comment);
        if (fitted != null) val = fitted;
        if (whole && val != null && num(String.valueOf(val)) != null) {
          String lit = ConfigEdit.literal(before, val);
          if (lit != null) val = lit;
        }
        v.add(show(val));
      }
      return "light/reduced/high/full: " + String.join(" / ", v);
    }

    void leftAlone(Entry e, String why) {
      left.append("  ").append(e.name()).append(" - ").append(e.feature().label.toLowerCase(Locale.ROOT)).append(": ").append(why).append('\n');
    }

    void save(Path dir, Rules rules) {
      StringBuilder out = new StringBuilder();
      out.append("# Auto Settings Adjuster: what it changes in this game's other mods. Rewritten on every launch, so\n");
      out.append("# changes here do nothing: use rules.txt. Levels: light / reduced / high / full (the full level is the\n");
      out.append("# pack's own value from pack-values.txt).\n");
      if (!rules.usePackValues) out.append("# rules.txt: pack-values: ignore (Auto's own values are used)\n");
      out.append(used.length() == 0 ? "\nNo other mod Auto knows is installed: it tunes the game's own video settings only.\n" : used);
      if (left.length() > 0) out.append("\nLeft alone:\n").append(left);
      try {
        Files.createDirectories(dir);
        Path f = dir.resolve(FILE);
        String text = out.toString();
        if (!Files.exists(f) || !Files.readString(f, StandardCharsets.UTF_8).equals(text)) ConfigEdit.writeAtomic(f, text);
      } catch (Exception e) {
        FpsTuner.LOG.warn("Could not save {}: {}", FILE, e.toString());
      }
    }
  }
}
