package gg.autosettings;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

/**
 * Offline test of Auto Settings Adjuster's per-mod settings (Support): runs the real code on copies of real config
 * files, over many combinations of installed mods and every preset, and on small made-up files for the rules.
 *
 *   java -cp <classes>;<game classpath>;<this> gg.autosettings.SupportTest <work dir> <config dir>...
 *
 * Every config dir is a source of real files (the first one that has a file wins). Prints FAIL lines and a total.
 */
public class SupportTest {
  static int checks, fails;

  static void check(boolean ok, String what) {
    checks++;
    if (!ok) { fails++; System.out.println("FAIL " + what); }
  }

  public static void main(String[] a) throws Exception {
    Path work = Path.of(a[0]);
    List<Path> sources = new ArrayList<>();
    for (int i = 1; i < a.length; i++) sources.add(Path.of(a[i]));
    Files.createDirectories(work);

    Set<String> allIds = new LinkedHashSet<>();
    for (Support.Entry e : Support.ALL) for (String id : e.mods().split("\\|")) allIds.add(id);
    Set<String> files = new LinkedHashSet<>();
    for (Support.Entry e : Support.ALL) for (String f : e.file().split("\\|")) files.add(f);

    // the real files Auto knows, from the first source that has each
    Map<String, String> real = new TreeMap<>();
    for (String f : files) for (Path src : sources) {
      Path p = src.resolve(f);
      if (Files.isRegularFile(p)) { real.put(f, Files.readString(p, StandardCharsets.UTF_8)); break; }
    }
    System.out.println("real config files found: " + real.size() + " of " + files.size());
    for (String f : files) if (!real.containsKey(f)) System.out.println("  (no real copy of " + f + ")");

    PerformancePresets.Preset[] presets = PerformancePresets.Preset.values();

    // 1. no other mod: nothing is changed
    run(work.resolve("none"), real, Set.of(), presets);
    // 2. every mod at once, and each pack-like set
    run(work.resolve("all"), real, allIds, presets);
    // 3. random combinations
    Random rnd = new Random(42);
    List<String> ids = new ArrayList<>(allIds);
    for (int i = 0; i < 300; i++) {
      Set<String> pick = new LinkedHashSet<>();
      for (String id : ids) if (rnd.nextInt(3) == 0) pick.add(id);
      if (pick.contains("sodium") && pick.contains("embeddium")) pick.remove(rnd.nextBoolean() ? "sodium" : "embeddium");
      run(work.resolve("rnd" + i), real, pick, new PerformancePresets.Preset[]{presets[rnd.nextInt(presets.length)], presets[rnd.nextInt(presets.length)]});
    }
    // 4. rules and pack values on made-up files
    unit(work.resolve("unit"));

    System.out.println(checks + " checks, " + fails + " failed");
    System.exit(fails == 0 ? 0 : 1);
  }

  /** A fresh copy of the real files, then each preset in turn, and every check after each. */
  static void run(Path dir, Map<String, String> real, Set<String> installed, PerformancePresets.Preset[] order) throws Exception {
    deleteTree(dir);
    for (Map.Entry<String, String> f : real.entrySet()) write(dir.resolve(f.getKey()), f.getValue());
    Support.reset();
    Mods.override = installed::contains;
    Map<String, String> original = snapshot(dir, real.keySet());
    for (PerformancePresets.Preset pr : order) {
      GfxSettings s = pr.settings();
      Map<String, String> before = snapshot(dir, real.keySet());
      List<String> problems = new ArrayList<>();
      try {
        Support.applyAll(s, dir, problems);
      } catch (Throwable t) {
        check(false, dir.getFileName() + " " + pr + ": " + t);
        t.printStackTrace(System.out);
        continue;
      }
      check(problems.isEmpty(), dir.getFileName() + " " + pr + " problems: " + problems);
      Map<String, String> after = snapshot(dir, real.keySet());
      checkChanges(dir.getFileName() + " " + pr, before, after, installed, s);
      // the same again changes nothing
      Support.applyAll(s, dir, problems);
      check(snapshot(dir, real.keySet()).equals(after), dir.getFileName() + " " + pr + ": a second run changed files");
    }
    // ending on Ultra: every value the pack's own (where Auto knows it), except values picked for the PC
    if (order[order.length - 1] == PerformancePresets.Preset.ULTRA && order.length > 1) checkUltraRestores(dir, original, installed);
    check(Files.exists(dir.resolve(Support.DIR).resolve("rules.txt")), dir.getFileName() + ": rules.txt written");
    check(Files.exists(dir.resolve(Support.DIR).resolve("what-auto-changes.txt")), dir.getFileName() + ": report written");
  }

  /** Only installed mods' files, only the keys Auto names, the same kind of value, inside the mod's stated range. */
  static void checkChanges(String what, Map<String, String> before, Map<String, String> after, Set<String> installed, GfxSettings s) throws Exception {
    for (String f : before.keySet()) {
      String b = before.get(f), n = after.get(f);
      if (b.equals(n)) continue;
      List<Support.Entry> owners = new ArrayList<>();
      for (Support.Entry e : Support.ALL) {
        boolean inst = false;
        for (String id : e.mods().split("\\|")) if (installed.contains(id)) inst = true;
        for (String ef : e.file().split("\\|")) if (ef.equals(f) && inst) owners.add(e);
      }
      check(!owners.isEmpty(), what + ": " + f + " changed but none of its mods is installed");
      ConfigEdit.Fmt fmt = ConfigEdit.fmtOf(f);
      Map<String, List<int[]>> sb = spans(b, fmt), sa = spans(n, fmt);
      check(sb.keySet().equals(sa.keySet()), what + ": " + f + " keys added or removed");
      for (String key : sb.keySet()) {
        if (!sa.containsKey(key) || sb.get(key).size() != sa.get(key).size()) continue;
        for (int i = 0; i < sb.get(key).size(); i++) {
          String vb = b.substring(sb.get(key).get(i)[0], sb.get(key).get(i)[1]).trim();
          String va = n.substring(sa.get(key).get(i)[0], sa.get(key).get(i)[1]).trim();
          if (vb.equals(va)) continue;
          boolean named = false;
          for (Support.Entry e : owners) for (Support.Setting w : e.settings().apply(s)) if (matches(w.path(), key, sb)) named = true;
          check(named, what + ": " + f + " " + key + " changed (" + vb + " -> " + va + ") but Auto does not name it");
          check(kind(vb).equals(kind(va)), what + ": " + f + " " + key + " changed kind " + vb + " -> " + va);
          if (fmt == ConfigEdit.Fmt.TOML) {
            ConfigEdit.Doc d = docOf(n, fmt);
            double[] r = ConfigEdit.range(d.comment(key));
            Double v = Support.num(Support.unquote(va));
            if (r != null && v != null) check(v >= r[0] - 1e-9 && v <= r[1] + 1e-9, what + ": " + f + " " + key + " = " + va + " outside the mod's range");
            List<String> ok = ConfigEdit.allowed(d.comment(key));
            if (ok != null) check(ok.contains(Support.unquote(va)), what + ": " + f + " " + key + " = " + va + " not in the mod's list");
          }
        }
      }
    }
  }

  /** After going down and back up to Ultra, the settings Auto knows the pack's value of are that value again. */
  static void checkUltraRestores(Path dir, Map<String, String> original, Set<String> installed) throws Exception {
    Path pv = dir.resolve(Support.DIR).resolve("pack-values.txt");
    if (!Files.exists(pv)) return;
    GfxSettings ultra = PerformancePresets.Preset.ULTRA.settings();
    Map<String, Support.Want> wants = new HashMap<>();
    for (Support.Entry e : Support.ALL) for (String f : e.file().split("\\|")) for (Support.Setting w : e.settings().apply(ultra)) wants.put(f + " | " + w.path(), w.want());
    for (String line : Files.readAllLines(pv, StandardCharsets.UTF_8)) {
      if (line.startsWith("#") || line.isBlank()) continue;
      String[] p = line.split(" \\| ", -1);
      if (p.length != 4 || p[2].equals("?")) continue;
      String key = p[0] + " | " + p[1];
      Support.Want w = wants.get(key);
      if (w == null || w instanceof Support.Fixed || (w instanceof Support.Capped c && !c.top())) continue;
      if (p[1].contains("distantRainCurtains")) continue; // off with shaders, by design
      ConfigEdit.Doc d = ConfigEdit.load(dir.resolve(p[0]), ConfigEdit.fmtOf(p[0]));
      String now = d == null ? null : d.value(p[1]);
      check(now != null && Support.same(p[2], now), dir.getFileName() + " Ultra: " + key + " = " + now + ", the pack's own is " + p[2]);
    }
  }

  static boolean matches(String settingPath, String key, Map<String, List<int[]>> spans) {
    for (String alt : settingPath.split("\\|")) {
      if (alt.startsWith("?")) {
        String k = alt.substring(1);
        if (key.equals(k) || key.endsWith("." + k)) return true;
      } else if (alt.equals(key)) return true;
    }
    return false;
  }

  static String kind(String lit) {
    if (lit.startsWith("\"") || lit.startsWith("'")) return "text";
    if (lit.equals("true") || lit.equals("false")) return "bool";
    if (lit.matches("[-+]?\\d[\\d_]*")) return "whole";
    if (lit.matches("[-+]?[\\d.]+([eE][-+]?\\d+)?")) return "decimal";
    return "word";
  }

  static Map<String, List<int[]>> spans(String text, ConfigEdit.Fmt fmt) {
    return switch (fmt) {
      case TOML -> ConfigEdit.tomlSpans(text);
      case JSON -> ConfigEdit.jsonSpans(text);
      case PROPERTIES -> ConfigEdit.propertySpans(text);
    };
  }

  static ConfigEdit.Doc docOf(String text, ConfigEdit.Fmt fmt) throws Exception {
    Path tmp = Files.createTempFile("doc", ".tmp");
    Files.writeString(tmp, text, StandardCharsets.UTF_8);
    ConfigEdit.Doc d = ConfigEdit.load(tmp, fmt);
    Files.delete(tmp);
    return d;
  }

  // ------------------------------------------------------------------ rules and pack values on made-up files

  static void unit(Path dir) throws Exception {
    GfxSettings low = PerformancePresets.Preset.LOW.settings(), ultra = PerformancePresets.Preset.ULTRA.settings();
    Set<String> mods = Set.of("particle_core", "createbigcannons", "lambdynlights", "aeronauticswinds", "simpleclouds",
        "sodium_dynamic_lights", "distanthorizons", "moreculling");

    // pack value 2048: Low writes half of it, Ultra writes it back
    fresh(dir, mods);
    write(dir.resolve("particle_core_config.toml"), "maxParticlesPerSheet = 2048\nparticleRenderDistanceMultiplier = 1.0\nreduceDecreasedChance = 0.0\n");
    apply(dir, low);
    check(val(dir, "particle_core_config.toml", "maxParticlesPerSheet").equals("1024"), "Low: half of the pack's 2048 = 1024, got " + val(dir, "particle_core_config.toml", "maxParticlesPerSheet"));
    check(val(dir, "particle_core_config.toml", "reduceDecreasedChance").equals("0.3"), "Low: reduceDecreasedChance 0.3, got " + val(dir, "particle_core_config.toml", "reduceDecreasedChance"));
    apply(dir, ultra);
    check(val(dir, "particle_core_config.toml", "maxParticlesPerSheet").equals("2048"), "Ultra: the pack's own 2048");
    check(val(dir, "particle_core_config.toml", "reduceDecreasedChance").equals("0.0"), "Ultra: reduceDecreasedChance back to 0.0");
    // changed without Auto: the new value is the pack's own
    write(dir.resolve("particle_core_config.toml"), "maxParticlesPerSheet = 8000\nparticleRenderDistanceMultiplier = 1.0\nreduceDecreasedChance = 0.0\n");
    apply(dir, low);
    check(val(dir, "particle_core_config.toml", "maxParticlesPerSheet").equals("4000"), "after an outside change to 8000, Low = 4000, got " + val(dir, "particle_core_config.toml", "maxParticlesPerSheet"));

    // a mod saves back a value Auto wrote earlier (it read the file before Auto's last write): not a pack change
    fresh(dir, mods);
    write(dir.resolve("particle_core_config.toml"), "maxParticlesPerSheet = 2048\n");
    apply(dir, low);                                       // writes 1024
    apply(dir, PerformancePresets.Preset.MEDIUM.settings()); // writes 1536
    write(dir.resolve("particle_core_config.toml"), "maxParticlesPerSheet = 1024\n");
    apply(dir, PerformancePresets.Preset.HIGH.settings());
    check(val(dir, "particle_core_config.toml", "maxParticlesPerSheet").equals("2048"), "stale 1024 saved back: High still the pack's 2048, got " + val(dir, "particle_core_config.toml", "maxParticlesPerSheet"));
    write(dir.resolve("particle_core_config.toml"), "maxParticlesPerSheet = 3000\n");
    apply(dir, low);
    check(val(dir, "particle_core_config.toml", "maxParticlesPerSheet").equals("1500"), "a new value 3000: Low = 1500, got " + val(dir, "particle_core_config.toml", "maxParticlesPerSheet"));
    apply(dir, ultra);
    check(val(dir, "particle_core_config.toml", "maxParticlesPerSheet").equals("3000"), "a new value 3000: Ultra = 3000, got " + val(dir, "particle_core_config.toml", "maxParticlesPerSheet"));

    // a multiplier of 1.0 is lowered like any other value; a whole-number count never drops to 0
    fresh(dir, mods);
    write(dir.resolve("aeronauticswinds-client.toml"), "[particles]\nstormEffectAmount = 1.0\nwindParticleAmount = 0.65\n");
    write(dir.resolve("createbigcannons-client.toml"), "[client]\nfluidBlobParticleCount = 1\n");
    apply(dir, low);
    check(val(dir, "aeronauticswinds-client.toml", "particles.stormEffectAmount").equals("0.25"), "multiplier 1.0 on Low = 0.25, got " + val(dir, "aeronauticswinds-client.toml", "particles.stormEffectAmount"));
    check(val(dir, "createbigcannons-client.toml", "client.fluidBlobParticleCount").equals("1"), "a count of 1 stays 1 on Low, got " + val(dir, "createbigcannons-client.toml", "client.fluidBlobParticleCount"));

    // a frame rate held at a round number by something outside the game is not lowered against
    check(FpsTuner.heldByOutsideLimit(59.6, 58.8) == 60, "steady 60: an outside limit");
    check(FpsTuner.heldByOutsideLimit(29.9, 29.4) == 30, "steady 30 (battery saver): an outside limit");
    check(FpsTuner.heldByOutsideLimit(58.0, 41.0) == 0, "uneven around 60: a struggling PC, not a limit");
    check(FpsTuner.heldByOutsideLimit(66.0, 63.0) == 0, "steady 66: no common limit, so Auto may lower");
    check(FpsTuner.heldByOutsideLimit(46.0, 45.0) == 0, "46 is between the 45 and 48 limits: not held by either");

    // the ways mods write a range and a list of values in their comments
    double[] r1 = ConfigEdit.range("# Range: 0 ~ 64");
    check(r1 != null && r1[0] == 0 && r1[1] == 64, "range with ~");
    double[] r2 = ConfigEdit.range("// Range: 16 - 64, default: 40");
    check(r2 != null && r2[0] == 16 && r2[1] == 64, "range with - (Dynamic Surroundings)");
    double[] r3 = ConfigEdit.range("// Range: 0.5 - 4, step: 0.1, default: 1.0");
    check(r3 != null && r3[0] == 0.5 && r3[1] == 4, "decimal range with -");
    double[] r4 = ConfigEdit.range("# Range: -10.0 ~ 10.0");
    check(r4 != null && r4[0] == -10 && r4[1] == 10, "negative range");
    check(String.valueOf(ConfigEdit.allowed("# Allowed Values: OFF, FAST, FANCY")).equals("[OFF, FAST, FANCY]"), "allowed values");
    check(String.valueOf(ConfigEdit.allowed("// Values: FAST, FANCY, FABULOUS, default: \"FANCY\"")).equals("[FAST, FANCY, FABULOUS]"),
        "values with a default: " + ConfigEdit.allowed("// Values: FAST, FANCY, FABULOUS, default: \"FANCY\""));
    check(ConfigEdit.allowed("#Values over 10000 are not recommend") == null, "a sentence about values is not a list");
    check(Support.fit(20, "// Range: 16 - 64, default: 32") .equals(20) && Support.fit(8, "// Range: 16 - 64").equals(16.0), "a value is kept inside a range with -");

    // a small count at the mod's usual value is the pack's own, even when a lower level rounds to the same number
    Support.Want conifer = Support.share("leaf_settings.coniferLeafSpawnRate", 0, 2, 0.4, 0.6, 0.8).want();
    check(!Support.autoWritten(conifer, "2"), "the usual 2 is the pack's own (1.6 rounds to 2 too)");
    check(Support.autoWritten(conifer, "1"), "1 looks like Auto's light level (0.8 written as 1)");

    // a config saved with a byte-order mark: its first section is still found, and no temp file is left behind
    fresh(dir, Set.of("aeronauticswinds", "sound_physics_remastered"));
    write(dir.resolve("aeronauticswinds-client.toml"), "﻿[particles]\nstormEffectAmount = 1.0\n");
    write(dir.resolve("sound_physics_remastered/soundphysics.properties"), "﻿enabled=true\nmax_sound_processing_distance=512.0\n");
    apply(dir, low);
    check(val(dir, "aeronauticswinds-client.toml", "particles.stormEffectAmount").equals("0.25"), "BOM toml: first section found, got " + val(dir, "aeronauticswinds-client.toml", "particles.stormEffectAmount"));
    check(java.nio.file.Files.readString(dir.resolve("aeronauticswinds-client.toml")).startsWith("﻿[particles]"), "BOM toml: the mark and the section line are kept");
    check(val(dir, "sound_physics_remastered/soundphysics.properties", "max_sound_processing_distance").equals("256.0"), "BOM properties: key found, got " + val(dir, "sound_physics_remastered/soundphysics.properties", "max_sound_processing_distance"));
    try (var w = java.nio.file.Files.walk(dir)) { check(w.noneMatch(f -> f.toString().endsWith(".asa-tmp")), "no temp files left after writing"); }

    // a value that looks like Auto's own lower level (8192 = half of 16384) is not taken as the pack's own
    fresh(dir, mods);
    write(dir.resolve("particle_core_config.toml"), "maxParticlesPerSheet = 8192\n");
    apply(dir, ultra);
    check(val(dir, "particle_core_config.toml", "maxParticlesPerSheet").equals("16384"), "Auto-looking 8192: Ultra uses the usual 16384, got " + val(dir, "particle_core_config.toml", "maxParticlesPerSheet"));

    // an older Auto ran here: values are not trusted
    fresh(dir, mods);
    write(dir.resolve("particle_core_config.toml"), "maxParticlesPerSheet = 3000\n");
    Support.oldAutoFound(dir);
    apply(dir, ultra);
    check(val(dir, "particle_core_config.toml", "maxParticlesPerSheet").equals("16384"), "after an older Auto: Ultra uses the usual 16384, got " + val(dir, "particle_core_config.toml", "maxParticlesPerSheet"));

    // switched off in the pack: stays off, at every level
    fresh(dir, mods);
    String cbc = "[client]\n\tfluidBlobParticleCount = 20\n\t[client.bigCannonBlast]\n\t\tshowExtraSmoke = false\n\t\tshowExtraFlames = true\n"
        + "\t[client.flakClouds]\n\t\tshowExtraFlames = true\n\t\tshowExtraShockwave = true\n\t\tshowExtraTrails = true\n"
        + "\t[client.shrapnelClouds]\n\t\tshowExtraFlames = true\n\t\tshowExtraShockwave = true\n"
        + "\t[client.fluidShellClouds]\n\t\tshowExtraFlames = true\n\t\tshowExtraShockwave = true\n\t[client.shellExplosions]\n\t\tshowExtraTrails = true\n";
    write(dir.resolve("createbigcannons-client.toml"), cbc);
    apply(dir, ultra);
    check(val(dir, "createbigcannons-client.toml", "client.bigCannonBlast.showExtraSmoke").equals("false"), "pack's off stays off on Ultra");
    apply(dir, low);
    for (String sec : List.of("bigCannonBlast", "flakClouds", "shrapnelClouds", "fluidShellClouds"))
      check(val(dir, "createbigcannons-client.toml", "client." + sec + ".showExtraFlames").equals("false"), "Low: " + sec + " flames off");
    apply(dir, ultra);
    for (String sec : List.of("bigCannonBlast", "flakClouds", "shrapnelClouds", "fluidShellClouds"))
      check(val(dir, "createbigcannons-client.toml", "client." + sec + ".showExtraFlames").equals("true"), "Ultra: " + sec + " flames back on");

    // the mod's own switch is off: left alone
    fresh(dir, mods);
    write(dir.resolve("lambdynlights.toml"), "mode = \"off\"\n[adaptive_ticking]\nslow = 5\nslower = 8\n");
    write(dir.resolve("aeronauticswinds-client.toml"), "[clouds]\nenableCustomClouds = false\ncloudStyle = \"SMOOTH\"\n");
    apply(dir, low);
    check(val(dir, "lambdynlights.toml", "mode").equals("off"), "LambDynLights off in the pack: left alone");
    check(val(dir, "lambdynlights.toml", "adaptive_ticking.slow").equals("5"), "LambDynLights off: its other settings left alone too");
    check(val(dir, "aeronauticswinds-client.toml", "clouds.cloudStyle").equals("SMOOTH"), "Atmospherics clouds off: cloudStyle left alone");
    check(!Support.names(Support.Feature.LIGHTS).contains("LambDynamicLights"), "LambDynLights off: not listed as in charge");

    // the mod's own range and list of values
    fresh(dir, mods);
    write(dir.resolve("simpleclouds-client.toml"), "[performance]\n\tlevelOfDetail = \"HIGH\"\n\t[performance.mesh_generation]\n\t\t# Range: 1 ~ 32\n\t\tframesToGenerateMesh = 30\n[debug]\n\trenderClouds = true\n");
    write(dir.resolve("sodiumdynamiclights-client.toml"), "[sodiumdynamiclights]\n\t#Allowed Values: OFF, FAST, REALTIME\n\tmode = \"REALTIME\"\n");
    GfxSettings offClouds = low.copy();
    offClouds.clouds = "OFF";
    apply(dir, offClouds);
    check(val(dir, "simpleclouds-client.toml", "performance.mesh_generation.framesToGenerateMesh").equals("32"), "range 1 ~ 32: 60 kept at 32, got " + val(dir, "simpleclouds-client.toml", "performance.mesh_generation.framesToGenerateMesh"));
    check(val(dir, "sodiumdynamiclights-client.toml", "sodiumdynamiclights.mode").equals("REALTIME"), "SLOW not in the mod's list: left alone");

    // rules.txt
    fresh(dir, mods);
    write(dir.resolve("particle_core_config.toml"), "maxParticlesPerSheet = 16384\nparticleRenderDistanceMultiplier = 1.0\n");
    write(dir.resolve("moreculling.toml"), "itemFrameLODRange = 16\n");
    write(dir.resolve("mymod-client.toml"), "[a]\nb = 50\n");
    write(dir.resolve("DistantHorizons.toml"), "[client.advanced.graphics.genericRendering]\nenableCloudRendering = true\nenableMultiLayerClouds = true\n");
    write(dir.resolve("simpleclouds-client.toml"), "[performance]\n\tlevelOfDetail = \"HIGH\"\n[debug]\n\trenderClouds = true\n");
    write(dir.resolve(Support.DIR).resolve("rules.txt"), "skip: moreculling\nvalues: particle_core_config.toml | maxParticlesPerSheet | 100, 200, 300, pack\n"
        + "skip: particle_core_config.toml | particleRenderDistanceMultiplier\nvalues: mymod-client.toml | a.b | 1, 2, 3, pack\nin-charge: clouds | simpleclouds\n");
    apply(dir, low);
    check(val(dir, "moreculling.toml", "itemFrameLODRange").equals("16"), "rules skip: mod left alone");
    check(val(dir, "particle_core_config.toml", "maxParticlesPerSheet").equals("100"), "rules values: Low = 100, got " + val(dir, "particle_core_config.toml", "maxParticlesPerSheet"));
    check(val(dir, "particle_core_config.toml", "particleRenderDistanceMultiplier").equals("1.0"), "rules skip: setting left alone");
    check(val(dir, "mymod-client.toml", "a.b").equals("1"), "rules values for an unknown mod: Low = 1, got " + val(dir, "mymod-client.toml", "a.b"));
    check(val(dir, "DistantHorizons.toml", "client.advanced.graphics.genericRendering.enableMultiLayerClouds").equals("true"), "in-charge clouds = simpleclouds: Distant Horizons clouds left alone");
    check(val(dir, "simpleclouds-client.toml", "performance.levelOfDetail").equals("MEDIUM"), "in-charge: Simple Clouds tuned (Low clouds fast = MEDIUM), got " + val(dir, "simpleclouds-client.toml", "performance.levelOfDetail"));
    apply(dir, ultra);
    check(val(dir, "mymod-client.toml", "a.b").equals("50"), "rules values: Ultra = pack (50), got " + val(dir, "mymod-client.toml", "a.b"));
    check(val(dir, "particle_core_config.toml", "maxParticlesPerSheet").equals("16384"), "rules values: Ultra = pack");

    // pack-values: ignore
    fresh(dir, mods);
    write(dir.resolve("particle_core_config.toml"), "maxParticlesPerSheet = 2048\n");
    write(dir.resolve(Support.DIR).resolve("rules.txt"), "pack-values: ignore\n");
    apply(dir, ultra);
    check(val(dir, "particle_core_config.toml", "maxParticlesPerSheet").equals("16384"), "pack-values ignore: Ultra = Auto's 16384");

    // a key that is in the file twice is never changed
    fresh(dir, mods);
    write(dir.resolve("moreculling.toml"), "[a]\nitemFrameLODRange = 16\n[b]\nitemFrameLODRange = 16\n");
    apply(dir, low);
    check(Files.readString(dir.resolve("moreculling.toml")).equals("[a]\nitemFrameLODRange = 16\n[b]\nitemFrameLODRange = 16\n"), "a key twice: file unchanged");

    // a bad rules line is reported, the rest still works
    fresh(dir, mods);
    write(dir.resolve("particle_core_config.toml"), "maxParticlesPerSheet = 16384\n");
    write(dir.resolve(Support.DIR).resolve("rules.txt"), "nonsense here\nvalues: particle_core_config.toml | maxParticlesPerSheet | 1, 2\n");
    List<String> problems = new ArrayList<>();
    Support.applyAll(low, dir, problems);
    check(problems.size() == 2, "two bad rules lines reported, got " + problems);
    check(val(dir, "particle_core_config.toml", "maxParticlesPerSheet").equals("8192"), "bad rules ignored: Low = 8192");

    // a switch turned off in the mod's menu and later on again stays as the player sets it, both times
    String snd = "sound_physics_remastered/soundphysics.properties";
    GfxSettings medium = PerformancePresets.Preset.MEDIUM.settings();
    fresh(dir, Set.of("sound_physics_remastered", "distanthorizons", "dhturbo"));
    write(dir.resolve(snd), "enabled=true\n");
    launch(dir, medium);
    for (int round = 0; round < 3; round++) {
      for (String v : new String[]{"false", "true"}) {
        write(dir.resolve(snd), "enabled=" + v + "\n");
        launch(dir, medium);
        check(val(dir, snd, "enabled").equals(v), "switch set to " + v + " in round " + round + " stays, got " + val(dir, snd, "enabled"));
        launch(dir, medium);
        check(val(dir, snd, "enabled").equals(v), "and at the next start too (" + v + ", round " + round + ")");
      }
    }
    // twice in one session, with a tuning step in between
    write(dir.resolve(snd), "enabled=false\n");
    apply(dir, medium);
    write(dir.resolve(snd), "enabled=true\n");
    launch(dir, medium);
    check(val(dir, snd, "enabled").equals("true"), "off, a tuning step, on again in one session: stays on");
    // records written by 1.0.1 (false set by the player, an old true of Auto's behind it): right from the second change on
    write(dir.resolve(Support.DIR).resolve("pack-values.txt"), snd + " | enabled | false | false | true\n");
    write(dir.resolve(snd), "enabled=true\n");
    launch(dir, medium);
    write(dir.resolve(snd), "enabled=true\n");
    launch(dir, medium);
    check(val(dir, snd, "enabled").equals("true"), "a switch stuck since 1.0.1 can be turned on again");

    // Distant Horizons' distance, detail and threads: a value Auto did not write is reported as the player's
    fresh(dir, Set.of("distanthorizons", "dhturbo"));
    String dh = "[client.advanced.graphics.quality]\nlodChunkRenderDistanceRadius = %s\nverticalQuality = \"%s\"\nhorizontalQuality = \"MEDIUM\"\n[common.multiThreading]\nnumberOfThreads = 8\n";
    write(dir.resolve("DistantHorizons.toml"), String.format(dh, 256, "EXTREME"));
    write(dir.resolve("dhturbo-common.toml"), "threads = 6\n");
    check(changes(medium, dir).isEmpty(), "nothing written yet: nothing is the player's");
    launch(dir, medium);
    check(changes(medium, dir).isEmpty(), "Auto's own values are not the player's: " + changes(medium, dir));
    write(dir.resolve("DistantHorizons.toml"), String.format(dh, 160, "HIGH").replace("numberOfThreads = 8", "numberOfThreads = 2"));
    write(dir.resolve("dhturbo-common.toml"), "threads = 5\n");
    Map<String, String> yours = changes(medium, dir);
    check(yours.equals(Map.of("dhRadius", "160", "dhVertical", "HIGH", "dhTurboThreads", "5")), "the player's three values found, got " + yours);
    GfxSettings kept = medium.copy();
    kept.fromMap(yours);
    launch(dir, kept);
    check(val(dir, "DistantHorizons.toml", "client.advanced.graphics.quality.lodChunkRenderDistanceRadius").equals("160"), "their distance stays");
    check(val(dir, "DistantHorizons.toml", "client.advanced.graphics.quality.verticalQuality").equals("HIGH"), "their detail stays");
    check(val(dir, "dhturbo-common.toml", "threads").equals("5"), "their Turbo threads stay");
    check(changes(kept, dir).isEmpty(), "and then nothing is new");
    // a tuning step, then the mod saves back what it read at the start: not the player's doing
    GfxSettings step = medium.copy();
    step.dhRadius = 48;
    apply(dir, step);
    write(dir.resolve("DistantHorizons.toml"), String.format(dh, 160, "HIGH").replace("numberOfThreads = 8", "numberOfThreads = 2"));
    check(!changes(step, dir).containsKey("dhRadius"), "an older value saved back by the mod is not the player's");
    // the very first start: Auto writes while Distant Horizons already holds the pack's values, and it saves those back
    for (boolean shipped : new boolean[]{false, true}) {
      fresh(dir, Set.of("distanthorizons"));
      write(dir.resolve("DistantHorizons.toml"), String.format(dh, 256, "EXTREME"));
      if (shipped) write(dir.resolve(Support.DIR).resolve("pack-values.txt"),
          "DistantHorizons.toml | client.advanced.graphics.quality.lodChunkRenderDistanceRadius|?lodChunkRenderDistanceRadius | ? | 192\n");
      apply(dir, medium);
      write(dir.resolve("DistantHorizons.toml"), String.format(dh, 256, "EXTREME"));
      check(changes(medium, dir).isEmpty(), "the pack's values saved back at the first start are not the player's: " + changes(medium, dir));
      launch(dir, medium);
      check(val(dir, "DistantHorizons.toml", "client.advanced.graphics.quality.lodChunkRenderDistanceRadius").equals("64"), "Auto's 64 is written again");
      write(dir.resolve("DistantHorizons.toml"), String.format(dh, 256, "EXTREME"));
      check("256".equals(changes(medium, dir).get("dhRadius")), "after a start with 64, 256 is the player's");
    }

    // Distant Horizons makes its file anew (another format number, or none was there): its defaults are not the player's
    for (String before : new String[]{"_version = 5\n", ""}) {
      fresh(dir, Set.of("distanthorizons"));
      if (!before.isEmpty()) write(dir.resolve("DistantHorizons.toml"), before + String.format(dh, 128, "MEDIUM"));
      launch(dir, medium);
      write(dir.resolve("DistantHorizons.toml"), "_version = 6\n" + String.format(dh, 256, "MEDIUM"));
      check(changes(medium, dir).isEmpty(), "a file the mod made anew holds nothing of the player's: " + changes(medium, dir));
      launch(dir, medium);
      write(dir.resolve("DistantHorizons.toml"), "_version = 6\n" + String.format(dh, 256, "MEDIUM"));
      check("256".equals(changes(medium, dir).get("dhRadius")), "from then on the same 256 is the player's");
    }

    // options.txt: one the game saved, a modpack's short one, none
    write(dir.resolve("o1.txt"), "version:3955\nrenderDistance:8\nkey_key.attack:key.mouse.left\n");
    write(dir.resolve("o2.txt"), "resourcePacks:[\"vanilla\"]\nincompatibleResourcePacks:[]\n");
    check(!OptionsReset.isReset(dir.resolve("o1.txt")), "a saved options.txt is not a reset");
    check(OptionsReset.isReset(dir.resolve("o2.txt")), "a pack's two lines are a reset");
    check(OptionsReset.isReset(dir.resolve("o3.txt")), "no options.txt is a reset");

    // memory advice, with what a PC really reports
    double[][] ram = {{7.9, 0}, {11.8, 6}, {15.3, 8}, {15.8, 8}, {23.7, 10}, {31.7, 10}, {61.6, 10}};
    for (double[] r : ram) check(HardwareTiers.suggestedRamGb(249, r[0]) == Math.min(8, (int) r[1]) && HardwareTiers.suggestedRamGb(300, r[0]) == (int) r[1], "memory advice for " + r[0] + " GB");
    GfxSettings m = new GfxSettings();
    m.fromMap(medium.toMap());
    check(m.toMap().equals(medium.toMap()), "every setting survives saving");
  }

  /** What Auto noted about the files when it last wrote to them (this-game.txt in the real thing). */
  static Map<String, String> stamps = Map.of();

  static Map<String, String> changes(GfxSettings s, Path dir) { return Support.playerChanges(s, dir, stamps); }

  static void launch(Path dir, GfxSettings s) {
    List<String> problems = new ArrayList<>();
    Support.applyAtLaunch(s, dir, problems);
    stamps = Support.fileStamps(dir);
    check(problems.isEmpty(), "launch problems: " + problems);
  }

  static void fresh(Path dir, Set<String> mods) throws Exception {
    deleteTree(dir);
    stamps = Map.of();
    Files.createDirectories(dir);
    Support.reset();
    Mods.override = mods::contains;
  }

  static void apply(Path dir, GfxSettings s) {
    List<String> problems = new ArrayList<>();
    Support.applyAll(s, dir, problems);
    stamps = Support.fileStamps(dir);
    check(problems.isEmpty(), "unit problems: " + problems);
  }

  static String val(Path dir, String file, String path) {
    ConfigEdit.Doc d = ConfigEdit.load(dir.resolve(file), ConfigEdit.fmtOf(file));
    String v = d == null ? null : d.value(path);
    return v == null ? "(missing)" : v;
  }

  static Map<String, String> snapshot(Path dir, Set<String> files) throws Exception {
    Map<String, String> m = new TreeMap<>();
    for (String f : files) {
      Path p = dir.resolve(f);
      m.put(f, Files.exists(p) ? Files.readString(p, StandardCharsets.UTF_8) : "");
    }
    return m;
  }

  static void write(Path p, String text) throws Exception {
    Files.createDirectories(p.getParent());
    Files.writeString(p, text, StandardCharsets.UTF_8);
  }

  static void deleteTree(Path p) throws Exception {
    if (!Files.exists(p)) return;
    try (var w = Files.walk(p)) {
      for (Path q : w.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(q);
    }
  }
}
