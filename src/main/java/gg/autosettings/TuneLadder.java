package gg.autosettings;

import java.util.List;
import java.util.function.Function;

/**
 * One-setting-at-a-time reductions used by the FPS tuner. Pure logic (testable without Minecraft).
 * Each step returns a description if it changed something, or null if that setting is already at its floor.
 */
public final class TuneLadder {
  private TuneLadder() {}

  public record Step(String name, boolean needsRestart, Function<GfxSettings, String> change) {}

  /**
   * Low average FPS. Instant settings first. Measured on a 4080 SUPER at 1440p: render distance 14 -> 12
   * gave +14%, clouds fancy -> fast gave nothing, so render distance goes before the small effects.
   */
  public static final List<Step> FPS = List.of(
      new Step("shaders", false, s -> { if (!s.shaders) return null; s.shaders = false; return "shaders off"; }),
      new Step("render", false, s -> { if (s.renderDistance <= 10) return null; s.renderDistance -= 2; return "render distance " + s.renderDistance; }),
      new Step("render2", false, s -> { if (s.renderDistance <= 8) return null; s.renderDistance -= 2; return "render distance " + s.renderDistance; }),
      new Step("clouds", false, s -> downStr(s, "clouds", "OFF", "FAST", "FANCY")),
      new Step("particles", false, s -> downStr(s, "particles", "DECREASED", "ALL")),
      new Step("biome", false, s -> { if (s.biomeBlend <= 1) return null; s.biomeBlend--; return "biome blend " + s.biomeBlend; }),
      new Step("entities", false, s -> { if (s.entityDistance <= 1.0) return null; s.entityDistance = Math.max(1.0, s.entityDistance - 0.25); return "entity distance " + Math.round(s.entityDistance * 100) + "%"; }),
      new Step("graphics", false, s -> downStr(s, "graphics", "FAST", "FANCY")),
      new Step("render3", false, s -> { if (s.renderDistance <= 8) return null; s.renderDistance -= 2; return "render distance " + s.renderDistance; }),
      // restart-only from here
      new Step("dh", true, s -> { if (s.dhRadius <= 32) return null; s.dhRadius = Math.max(32, s.dhRadius * 2 / 3 / 16 * 16); return "Distant Horizons " + s.dhRadius + " chunks"; }),
      new Step("dhQuality", true, s -> downStr(s, "dhVertical", "MEDIUM", "HIGH", "VERY_HIGH", "EXTREME")),
      new Step("dhShade", true, s -> { if (s.dhExtras <= 1) return null; s.dhExtras = 1; return "far terrain without ambient shading"; }),
      new Step("leaves", true, s -> downStr(s, "sodiumDetail", "FAST", "FANCY")),
      new Step("rain", true, s -> { if (s.weatherParticles <= 0.25) return null; s.weatherParticles = Math.max(0.25, s.weatherParticles * 0.7); return "weather particles lower"; }),
      new Step("sea", true, s -> { if (s.foliageSway) { s.foliageSway = false; return "plants stop swaying in the wind"; } if (s.waveQuality > 2) { s.waveQuality--; return "sea waves simpler"; } if (s.skyExtras) { s.skyExtras = false; return "far rain curtains off"; } return null; }),
      new Step("effects", true, s -> { if (s.fxDetail <= 0) return null; s.fxDetail--; return "other mods' extra effects lighter"; }),
      new Step("lights", true, s -> { String l = GfxSettings.down(s.dynLights, "fastest", "fast", "fancy"); if (l.equals(s.dynLights)) return null; s.dynLights = l; return "dynamic lights " + l; }),
      new Step("models", true, s -> { if (s.emfLod <= 16) return null; s.emfLod = s.emfLod > 20 ? 20 : 16; return "animated models in full detail to " + s.emfLod + " blocks"; })
  );

  /** Bad 1% lows: mostly CPU, chunk loading and background threads. */
  public static final List<Step> STUTTER = List.of(
      new Step("simulation", false, s -> { if (s.simulationDistance <= 5) return null; s.simulationDistance = Math.max(5, s.simulationDistance - 2); return "simulation distance " + s.simulationDistance; }),
      new Step("entities", false, s -> { if (s.entityDistance <= 1.0) return null; s.entityDistance = Math.max(1.0, s.entityDistance - 0.25); return "entity distance " + Math.round(s.entityDistance * 100) + "%"; }),
      new Step("particles", false, s -> downStr(s, "particles", "DECREASED", "ALL")),
      new Step("render", false, s -> { if (s.renderDistance <= 8) return null; s.renderDistance -= 2; return "render distance " + s.renderDistance; }),
      new Step("shaders", false, s -> { if (!s.shaders) return null; s.shaders = false; return "shaders off"; }),
      // restart-only from here
      new Step("dhThreads", true, s -> { if (s.dhThreads <= 2) return null; s.dhThreads--; return "Distant Horizons threads " + s.dhThreads; }),
      new Step("sound", true, s -> { if (!s.soundPhysics) return null; if (s.soundRays > 8) { s.soundRays = Math.max(8, s.soundRays / 2); s.soundOcclusionRays = Math.max(4, s.soundOcclusionRays / 2); return "Sound Physics " + s.soundRays + " rays"; } s.soundPhysics = false; return "Sound Physics off"; }),
      new Step("effects", true, s -> { if (s.fxDetail <= 0) return null; s.fxDetail--; return "other mods' extra effects lighter"; }),
      new Step("rain", true, s -> { if (s.weatherParticles <= 0.25) return null; s.weatherParticles = Math.max(0.25, s.weatherParticles * 0.7); return "weather particles lower"; }),
      new Step("dh", true, s -> { if (s.dhRadius <= 32) return null; s.dhRadius = Math.max(32, s.dhRadius * 2 / 3 / 16 * 16); return "Distant Horizons " + s.dhRadius + " chunks"; })
  );

  /**
   * Singleplayer world falling behind (built-in server ticks over 50 ms). Graphics can't fix that:
   * lighten what the world has to simulate and load. Entity distance is left out, it only changes drawing.
   * In singleplayer, render distance is also how many chunks the built-in server keeps loaded.
   */
  public static final List<Step> WORLD = List.of(
      new Step("simulation", false, s -> { if (s.simulationDistance <= 5) return null; s.simulationDistance = Math.max(5, s.simulationDistance - 2); return "simulation distance " + s.simulationDistance; }),
      new Step("render", false, s -> { if (s.renderDistance <= 10) return null; s.renderDistance -= 2; return "render distance " + s.renderDistance; }),
      // restart-only: Distant Horizons generating far terrain competes with the world for the CPU
      new Step("dhThreads", true, s -> { if (s.dhThreads <= 2) return null; s.dhThreads--; return "Distant Horizons threads " + s.dhThreads; }),
      new Step("dh", true, s -> { if (s.dhRadius <= 128) return null; s.dhRadius = Math.max(128, s.dhRadius * 2 / 3 / 16 * 16); return "Distant Horizons " + s.dhRadius + " chunks"; }),
      new Step("render2", false, s -> { if (s.renderDistance <= 8) return null; s.renderDistance -= 2; return "render distance " + s.renderDistance; })
  );

  /**
   * Only in the first 30 seconds of measuring, and only when the PC is far above the goal: raise ONE thing at a time.
   * Distant Horizons first (applies next launch, so at most once per session), then live settings. Simulation
   * distance and shaders are never raised: simulation is what stutters in this pack, shaders are the player's call.
   */
  public static final List<Step> RAISE = List.of(
      new Step("dh", true, s -> { if (s.dhRadius >= TuneLadder.raiseDhCap) return null; s.dhRadius = Math.min(TuneLadder.raiseDhCap, s.dhRadius + (TuneLadder.raiseBig ? 128 : 64)); return "Distant Horizons up to " + s.dhRadius + " chunks"; }),
      new Step("render", false, s -> { if (s.renderDistance >= 16) return null; s.renderDistance = Math.min(16, s.renderDistance + 2); return "render distance up to " + s.renderDistance; }),
      new Step("particles", false, s -> { if ("ALL".equals(s.particles)) return null; s.particles = "ALL"; return "all particles"; }),
      new Step("clouds", false, s -> { if ("FANCY".equals(s.clouds)) return null; s.clouds = "FANCY"; return "fancy clouds"; }),
      new Step("biome", false, s -> { if (s.biomeBlend >= 3) return null; s.biomeBlend++; return "biome blend " + s.biomeBlend; }),
      new Step("entities", false, s -> { if (s.entityDistance >= 1.25) return null; s.entityDistance = 1.25; return "entity distance 125%"; })
  );
  /** Set by the tuner before picking a raise: true when the PC is more than twice the goal (bigger DH jump). */
  static boolean raiseBig;
  /** Highest Distant Horizons distance a raise may reach: 512 (the server's own limit) needs lots of video memory. */
  static int raiseDhCap = 384;

  /**
   * Whether a step can change anything in this game (a step for a mod that is not installed is skipped). Set to
   * {@link Support#stepAvailable}; offline tests may replace it.
   */
  public static java.util.function.Predicate<String> available = Support::stepAvailable;

  /** Applies the first step of the ladder that changes something. Returns null if nothing is left to lower. */
  public static Step next(List<Step> ladder, GfxSettings s, StringBuilder description) {
    for (Step st : ladder) {
      if (!available.test(st.name())) continue;
      String d = st.change().apply(s);
      if (d != null) { description.append(d); return st; }
    }
    return null;
  }

  private static String downStr(GfxSettings s, String field, String... order) {
    String cur = switch (field) {
      case "clouds" -> s.clouds; case "particles" -> s.particles; case "graphics" -> s.graphics;
      case "dhVertical" -> s.dhVertical; case "sodiumDetail" -> s.sodiumDetail; default -> null;
    };
    String lower = GfxSettings.down(cur, order);
    if (lower == null || lower.equals(cur)) return null;
    switch (field) {
      case "clouds" -> s.clouds = lower; case "particles" -> s.particles = lower; case "graphics" -> s.graphics = lower;
      case "dhVertical" -> s.dhVertical = lower; case "sodiumDetail" -> s.sodiumDetail = lower; default -> {}
    }
    return field.replace("dhVertical", "Distant Horizons detail").replace("sodiumDetail", "leaves/weather") + " " + lower.toLowerCase();
  }
}
