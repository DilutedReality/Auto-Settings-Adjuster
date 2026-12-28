package gg.autosettings;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.ParticleStatus;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Graphics presets, per-setting smart tuning from the PC's specs, and applying settings to the game's video options,
 * Iris and (through {@link Support}) the costly settings of other installed mods. Works with no other mod at all.
 */
public final class PerformancePresets {

  // ------------------------------------------------------------------ presets

  public enum Preset {
    VIKING("Viking", "Laptops with integrated graphics. Frame rate first: 6 chunks, the plainest far terrain and effects, no shaders. Plainer than the other presets allow."),
    LOW("Low", "Weak PCs and laptops. Lighter effects, no shaders - but nothing that makes the world look broken."),
    MEDIUM("Medium", "Most PCs. Balanced view distance and effects, no shaders."),
    HIGH("High", "Strong PCs. Longer view, full effects, shaders on (Complementary Reimagined or BSL when installed, else your own shader pack)."),
    ULTRA("Ultra", "Gaming PCs. Far horizon, everything on, shaders on (Complementary Unbound or Reimagined when installed, else your own shader pack).");

    public final String label, description;
    Preset(String label, String description) { this.label = label; this.description = description; }

    /** Hand-picked steps; the settings of mods that are not installed are simply never written. */
    public GfxSettings settings() {
      if (this == VIKING) return viking();
      int t = ordinal() - 1; // Low = 0 ... Ultra = 3
      GfxSettings s = new GfxSettings();
      s.renderDistance = new int[]{8, 10, 12, 16}[t];
      s.simulationDistance = new int[]{5, 6, 6, 8}[t]; // in modded games stutter comes from simulation more than drawing
      s.biomeBlend = new int[]{1, 2, 2, 3}[t];
      s.graphics = t == 0 ? "FAST" : "FANCY";
      s.particles = t <= 1 ? "DECREASED" : "ALL";
      s.clouds = t <= 1 ? "FAST" : "FANCY";
      s.entityDistance = t == 3 ? 1.25 : 1.0;
      s.shaders = t >= 2;
      // "A|B" = use A if installed, otherwise B
      s.shaderPack = new String[]{"", "", "ComplementaryReimagined|BSL", "ComplementaryUnbound|ComplementaryReimagined"}[t];
      s.dhRadius = new int[]{32, 64, 128, 192}[t];
      s.dhThreads = new int[]{2, 2, 3, 4}[t];
      s.dhVertical = t <= 1 ? "MEDIUM" : "HIGH";
      s.dhHorizontal = t == 3 ? "HIGH" : "MEDIUM";
      s.dhExtras = t == 0 ? 1 : 2; // Low: far terrain without ambient shading
      s.weatherParticles = new double[]{0.25, 0.5, 0.75, 1.0}[t];
      s.soundPhysics = true;
      s.soundRays = new int[]{8, 12, 20, 28}[t];
      s.soundBounces = new int[]{2, 2, 3, 4}[t]; // the mod allows 2 at least (a 1 comes back as 2 after a restart)
      s.soundOcclusionRays = new int[]{4, 6, 10, 14}[t];
      s.sodiumDetail = t == 0 ? "FAST" : "FANCY";
      s.waveQuality = t == 3 ? 3 : 2;
      s.skyExtras = t >= 1; // (only shown while shaders are off, see rainCurtainsForShaders)
      s.foliageSway = t >= 2;
      s.emfLod = new int[]{12, 16, 20, 32}[t];
      s.dynLights = new String[]{"fastest", "fast", "fancy", "fancy"}[t];
      s.glassFx = t == 0 ? 1 : 2;
      s.waterCircles = new int[]{8, 12, 16, 16}[t];
      s.wakeParticles = new int[]{60, 100, 160, 160}[t];
      s.sprayDensity = new double[]{0.5, 0.75, 1.0, 1.0}[t];
      s.fxDetail = t;
      return s.applyFloors();
    }

    public List<String> summary() { return settings().summary(); }

    /**
     * Below Low, for a laptop whose processor and graphics are one chip (measured: Ryzen 5 6600H with Radeon
     * graphics at 1080p, on Auto's lowest settings: 43 FPS on average, 13 FPS in the worst 1 %, a frame over 50 ms
     * about once a second). On such a chip background work takes power and memory speed away from drawing, so this
     * preset cuts both: fewer real chunks and plainer far terrain for the graphics half, one Distant Horizons
     * thread, no Sound Physics and fewer simulated chunks for the processor half. Auto's usual floors are
     * skipped on purpose (GfxSettings.bare), so some things look plainer than on Low: the view is 6 chunks, biome
     * colours meet in a line, the sea waves only near you and distant mobs appear later.
     */
    private static GfxSettings viking() {
      GfxSettings s = new GfxSettings();
      s.bare = true;
      s.renderDistance = 6;
      s.simulationDistance = 5;
      s.biomeBlend = 0;
      s.graphics = "FAST";
      s.particles = "DECREASED"; // not minimal: spell particles would vanish
      s.clouds = "OFF";
      s.entityDistance = 0.75;
      s.shaders = false;
      s.shaderPack = "";
      s.dhRadius = 32;           // the horizon stays (airships), but drawn plainly
      s.dhThreads = 2;           // with 1, far terrain over new land took 45 s and more to show (same cap as Auto on built-in graphics)
      s.dhVertical = "LOW";
      s.dhHorizontal = "LOW";
      s.dhExtras = 0;            // what Distant Horizons' own low preset switches off, and a cheaper fade
      s.weatherParticles = 0.15;
      s.soundPhysics = false;
      s.soundRays = 8;
      s.soundBounces = 2;
      s.soundOcclusionRays = 4;
      s.sodiumDetail = "FAST";
      s.waveQuality = 1;
      s.skyExtras = false;
      s.foliageSway = false;
      s.emfLod = 8;
      s.dynLights = "fastest";
      s.glassFx = 1;
      s.waterCircles = 4;
      s.wakeParticles = 30;
      s.sprayDensity = 0.25;
      s.fxDetail = 0;
      return s;
    }
  }

  // ------------------------------------------------------------------ saved state (per player, game folder root)

  static Path stateFile() { return FMLPaths.GAMEDIR.get().resolve(AutoSettings.MOD_ID + ".txt"); }

  /**
   * The Gears & Grimoires modpack carried this mod as "Auto Graphics" before it was public. Its players keep their
   * mode, tuned settings and locks: the old state files are renamed to the new names once.
   */
  static void migrateOldState() {
    Path game = FMLPaths.GAMEDIR.get();
    // that Auto wrote its values into the mods' configs: they are not the pack's own (see Support)
    if (Files.exists(game.resolve("gg_compat_fixes-graphics.txt"))) Support.oldAutoFound(FMLPaths.CONFIGDIR.get());
    moveOnce(game.resolve("gg_compat_fixes-graphics.txt"), stateFile());
    moveOnce(game.resolve("gg_autographics-shaders.txt"), game.resolve(AutoSettings.MOD_ID + "-shaders.txt"));
  }

  private static void moveOnce(Path from, Path to) {
    try { if (Files.exists(from) && !Files.exists(to)) Files.move(from, to); }
    catch (Exception e) { FpsTuner.LOG.warn("Could not take over {}: {}", from.getFileName(), e.toString()); }
  }

  // read once, then kept in memory (the tuner asks every frame; save() keeps it current)
  private static String cachedMode;
  private static GfxSettings cachedSettings;

  public static boolean hasChosen() { return cachedMode != null || Files.exists(stateFile()); }

  private static synchronized void loadState() {
    if (cachedMode != null) return;
    String mode = "Custom";
    GfxSettings s = new GfxSettings();
    try {
      Path p = stateFile();
      if (Files.exists(p)) {
        List<String> lines = Files.readAllLines(p, StandardCharsets.UTF_8);
        String first = lines.stream().findFirst().orElse("Custom").trim();
        if (first.startsWith("mode=")) mode = first.substring(5);
        else if (first.startsWith("Auto:")) mode = "Auto"; // older format
        else if (!first.isEmpty()) mode = first;
        Map<String, String> m = new LinkedHashMap<>();
        for (String line : lines) {
          int i = line.indexOf('=');
          if (i > 0) m.put(line.substring(0, i).trim(), line.substring(i + 1).trim());
        }
        s.fromMap(m);
        try { autoSeconds = Long.parseLong(m.getOrDefault("autoSeconds", "0")); } catch (NumberFormatException ignored) {}
        shadersByPlayer = Boolean.parseBoolean(m.getOrDefault("shadersByPlayer", "false"));
        locked.clear();
        for (String k : m.getOrDefault("locked", "").split(","))
          if (LOCKABLE.containsKey(k.trim()) || MOD_LOCKABLE.containsKey(k.trim())) locked.add(k.trim());
        gameId = m.getOrDefault("game", "");
        restore = Boolean.parseBoolean(m.getOrDefault("restore", "false"));
        falseCloudLock = Boolean.parseBoolean(m.getOrDefault("falseCloudLock", "false"));
        cloudsLeft = Boolean.parseBoolean(m.getOrDefault("cloudsLeft", "false"));
        try { simulationGiven = Integer.parseInt(m.getOrDefault("simulationGiven", "0")); } catch (NumberFormatException e) { simulationGiven = 0; }
      } else {
        return; // nothing chosen yet: don't cache, so hasChosen() stays false until save()
      }
    } catch (Exception ignored) {}
    cachedMode = mode;
    cachedSettings = s;
  }

  /** "Auto", "Viking", "Low".."Ultra" or "Custom". */
  public static String mode() {
    loadState();
    return cachedMode == null ? "Custom" : cachedMode;
  }

  public static String current() { return mode(); }
  public static boolean isAuto() { return "Auto".equals(mode()); }

  /** Auto is running or has finished tuning (the player hasn't switched to a fixed preset or Custom). */
  static boolean isAutoFamily() { String m = mode(); return "Auto".equals(m) || AUTO_DONE.equals(m); }

  // ------------------------------------------------------------------ per-setting locks
  // A setting the player changes by hand is "locked": Auto leaves it alone (and the Sodium video screen draws a
  // gold border round it) while it keeps tuning everything else. Pause > Presets lets Auto have it back.

  /** The video settings Auto tunes, in screen order: key -> name shown to the player. */
  public static final Map<String, String> LOCKABLE = new LinkedHashMap<>();
  static {
    LOCKABLE.put("renderDistance", "Render distance");
    LOCKABLE.put("simulationDistance", "Simulation distance");
    LOCKABLE.put("graphics", "Graphics");
    LOCKABLE.put("particles", "Particles");
    LOCKABLE.put("clouds", "Clouds");
    LOCKABLE.put("entityDistance", "Entity distance");
    LOCKABLE.put("biomeBlend", "Biome blend");
  }
  /** Minecraft translation key of each lockable option (Sodium's screen uses the same names). */
  public static final Map<String, String> LOCK_KEYS = Map.of(
      "options.renderDistance", "renderDistance", "options.simulationDistance", "simulationDistance",
      "options.graphics", "graphics", "options.particles", "particles", "options.renderClouds", "clouds",
      "options.entityDistanceScaling", "entityDistance", "options.biomeBlendRadius", "biomeBlend");

  /** Values Auto picks for the PC in other mods' configs: the player's when they set them in that mod's menu. */
  static final Map<String, String> MOD_LOCKABLE = new LinkedHashMap<>();
  static {
    MOD_LOCKABLE.put("dhRadius", "Far terrain distance");
    MOD_LOCKABLE.put("dhVertical", "Far terrain detail");
    MOD_LOCKABLE.put("dhHorizontal", "Far terrain quality");
    MOD_LOCKABLE.put("dhThreads", "Far terrain threads");
    MOD_LOCKABLE.put("dhTurboThreads", "DH Turbo threads");
  }

  static String lockName(String key) { return LOCKABLE.getOrDefault(key, MOD_LOCKABLE.getOrDefault(key, key)); }

  private static final java.util.Set<String> locked = new java.util.LinkedHashSet<>();
  /** This game's own number, also written into the config folder: a folder without it came fresh from a modpack. */
  private static String gameId = "";

  public static synchronized java.util.Set<String> lockedKeys() { loadState(); return new java.util.LinkedHashSet<>(locked); }
  public static synchronized boolean isLocked(String key) { loadState(); return locked.contains(key); }

  /** The player gives a setting back to Auto: it gets the value of the current mode again. Returns problems. */
  public static synchronized List<String> unlock(String key) {
    lockChangesOfAMomentAgo(); // handing back one setting writes them all
    return locked.remove(key) ? giveBack(java.util.Set.of(key)) : List.of();
  }
  public static synchronized List<String> unlockAll() {
    java.util.Set<String> keys = lockedKeys(); // the ones on the page, not one that is only noticed now
    if (keys.isEmpty()) return List.of();
    lockChangesOfAMomentAgo();
    locked.removeAll(keys);
    return giveBack(keys);
  }

  /** Before the menu writes settings: what the player set in the same pause, in Video Settings or a mod's menu, is theirs first. */
  private static void lockChangesOfAMomentAgo() {
    lockModChanges();
    if (hasChosen() && !restore && !"Custom".equals(mode())) lockManualChanges();
  }

  private static List<String> giveBack(java.util.Set<String> keys) {
    GfxSettings s = loadSettings(), own = modeSettings();
    if (own == null) { save(mode(), s); return List.of(); } // Custom: nothing of Auto's to go back to
    Map<String, String> m = s.toMap(), o = own.toMap();
    for (String key : keys) m.put(key, o.get(key));
    s.fromMap(m);
    List<String> problems = applyKeepingShaders(s, false);
    save(mode(), s);
    if (isAuto()) FpsTuner.restart(); // it starts from this PC's values and measures again
    return problems;
  }

  /** What the current mode sets by itself: the preset's own values, for Auto the ones for this PC. Null in Custom. */
  private static GfxSettings modeSettings() {
    for (Preset p : Preset.values()) if (p.label.equals(mode())) return p.settings();
    return isAutoFamily() ? detect().tuned().copy() : null;
  }

  /** apply, but whatever shader pack is in use stays, and so does the shader switch. */
  private static List<String> applyKeepingShaders(GfxSettings s, boolean locksFromSaved) {
    String pack = s.shaderPack;
    Boolean live = irisShadersOn();
    if (live != null) s.shaders = live;
    s.shaderPack = "";
    List<String> problems = apply(s, locksFromSaved);
    s.shaderPack = pack;
    return problems;
  }

  /**
   * The game started without the player's options.txt (see {@link OptionsReset}): every video setting is Minecraft's
   * default. Puts the saved ones back, those the player had set by hand too.
   */
  static List<String> restoreAfterReset() {
    GfxSettings s = loadSettings();
    List<String> problems = applyKeepingShaders(s, true);
    restore = false;
    save(mode(), s);
    return problems;
  }

  /**
   * May this game's settings files have been replaced since Auto last ran (options.txt is new, the config folder is a
   * modpack's, or the mods changed, as with every modpack update)? What the player set was noted when the game last
   * closed, so anything else in the files now is Minecraft's or the pack's. Kept in the state file until the saved
   * settings are back, in case the first start after an update does not get that far.
   */
  static boolean needsRestore() { loadState(); return restore; }

  /**
   * Values the player set in another mod's own menu where Auto picks one for the PC: theirs from now on, like a video
   * setting changed by hand. Returns the names of the newly locked ones.
   */
  static synchronized List<String> lockModChanges() {
    List<String> names = new ArrayList<>();
    if (!configIsOurs() || modsChanged()) return names;
    GfxSettings s = loadSettings();
    Map<String, String> found = Support.playerChanges(s, FMLPaths.CONFIGDIR.get(), knownStamps());
    if (found.isEmpty()) return names;
    s.fromMap(found);
    for (String key : found.keySet()) if (locked.add(key)) names.add(lockName(key));
    save(mode(), s);
    return names;
  }

  private static boolean modsChanged() { return !Mods.stamp().equals(knownStamps().get("mods")); }

  private static Path marker() { return FMLPaths.CONFIGDIR.get().resolve(Support.DIR).resolve("this-game.txt"); }

  /** Did Auto write to this config folder before, in this game? Not when a modpack update has just replaced it. */
  private static boolean configIsOurs() {
    loadState();
    try { return !gameId.isEmpty() && Files.exists(marker()) && Files.readString(marker(), StandardCharsets.UTF_8).lines().anyMatch(l -> l.trim().equals(gameId)); }
    catch (Exception e) { return false; }
  }

  /** The installed mods and the format numbers of their files (see Support.fileStamps). */
  private static Map<String, String> stampsNow() {
    Map<String, String> out = Support.fileStamps(FMLPaths.CONFIGDIR.get());
    out.put("mods", Mods.stamp());
    return out;
  }

  /** The same at Auto's last write. */
  private static Map<String, String> knownStamps() {
    Map<String, String> out = new java.util.TreeMap<>();
    try {
      for (String line : Files.readAllLines(marker(), StandardCharsets.UTF_8)) {
        int i = line.lastIndexOf('=');
        if (i > 0 && !line.startsWith("#")) out.put(line.substring(0, i).trim(), line.substring(i + 1).trim());
      }
    } catch (Exception ignored) {}
    return out;
  }

  /**
   * A mod made its settings file anew while the game was starting (its format changed with an update, or the file was
   * missing): Auto's values, and the player's own ones that Auto keeps, go in again.
   */
  static void refillNewFiles() {
    if (!configIsOurs() || stampsNow().equals(knownStamps())) return;
    GfxSettings s = loadSettings();
    Boolean live = irisShadersOn();
    if (live != null) s.shaders = live;
    List<String> problems = new ArrayList<>(), files = Support.applyAll(s, FMLPaths.CONFIGDIR.get(), problems);
    markConfig();
    if (!files.isEmpty()) FpsTuner.LOG.info("A mod made its settings anew, Auto's values are in again (count from the next start): {}", String.join(", ", files));
    if (!problems.isEmpty()) FpsTuner.LOG.warn("Other mods' settings: {}", problems);
  }

  /** Called after Auto wrote the other mods' settings. */
  private static synchronized void markConfig() {
    Map<String, String> stamps = stampsNow();
    if (configIsOurs() && stamps.equals(knownStamps())) return;
    try {
      if (gameId.isEmpty()) gameId = Long.toHexString(new java.util.Random().nextLong() | 1L << 63);
      StringBuilder text = new StringBuilder("# Auto Settings Adjuster notes here what it wrote to, so it can tell your own changes from a modpack update's.").append(System.lineSeparator())
          .append(gameId).append(System.lineSeparator());
      stamps.forEach((file, v) -> text.append(file).append('=').append(v).append(System.lineSeparator()));
      ConfigEdit.writeAtomic(marker(), text.toString());
      if (hasChosen()) save(mode(), loadSettings()); // keeps the number
    } catch (Exception e) { FpsTuner.LOG.debug("No mark in the config folder: {}", e.toString()); }
  }

  /** Does this tuning step only change a locked setting? (then the tuner skips it) */
  static boolean isStepLocked(String step) {
    String key = switch (step) {
      case "render", "render2", "render3" -> "renderDistance";
      case "simulation" -> "simulationDistance";
      case "graphics" -> "graphics";
      case "particles" -> "particles";
      case "clouds" -> "clouds";
      case "entities" -> "entityDistance";
      case "biome" -> "biomeBlend";
      case "dh" -> "dhRadius";
      case "dhQuality" -> "dhVertical";
      case "dhThreads" -> "dhThreads";
      default -> null;
    };
    return key != null && isLocked(key);
  }

  /**
   * Lock every Auto-controlled setting the player changed by hand (live game differs from what Auto set), keep
   * their value as the saved one, and return the names of the newly locked settings (empty if none).
   */
  static synchronized List<String> lockManualChanges() {
    List<String> names = new ArrayList<>();
    GfxSettings saved = loadSettings(), live = saved.copy();
    boolean noted = lookAfterCloudsAgain(saved);
    syncFromLive(live);
    Map<String, String> a = saved.toMap(), b = live.toMap();
    for (String key : LOCKABLE.keySet()) {
      boolean differs = key.equals("simulationDistance")
          ? simulationGiven > 0 ? live.simulationDistance != simulationGiven
              : live.simulationDistance != saved.simulationDistance && live.simulationDistance != simulationInGame(saved)
          : key.equals("entityDistance") ? Math.abs(saved.entityDistance - live.entityDistance) > 0.01
          : !java.util.Objects.equals(a.get(key), b.get(key));
      if (differs && locked.add(key)) names.add(LOCKABLE.get(key).toLowerCase(java.util.Locale.ROOT));
    }
    GfxSettings keep = saved.copy();
    Map<String, String> km = keep.toMap();
    for (String key : LOCKABLE.keySet()) if (locked.contains(key)) km.put(key, b.get(key));
    if (simulationGiven == 0) { // a state file from 1.0.1
      simulationGiven = live.simulationDistance;
      noted = true;
    }
    if (noted || !names.isEmpty() || !km.equals(a)) { // (asked once a second: only a change is written)
      keep.fromMap(km);
      save(mode(), keep);
    }
    return names;
  }

  /** Overwrite locked settings in s with what the game has right now, so applying s leaves them as they are. */
  static void respectLocks(GfxSettings s) { respectLocks(s, false); }

  /** fromSaved: with the saved values instead (the game's own were reset). Other mods' values are always the saved ones. */
  private static void respectLocks(GfxSettings s, boolean fromSaved) {
    java.util.Set<String> keys = lockedKeys();
    if (keys.isEmpty()) return;
    GfxSettings live = s.copy();
    syncFromLive(live);
    Map<String, String> m = s.toMap(), l = live.toMap(), kept = loadSettings().toMap();
    boolean cloudsHidden = dhTurnsCloudsOff() || cloudsLeft;
    for (String key : keys)
      m.put(key, fromSaved || MOD_LOCKABLE.containsKey(key) || cloudsHidden && key.equals("clouds") ? kept.get(key) : l.get(key));
    s.fromMap(m);
  }

  /** A copy of the saved settings (safe to modify). */
  public static GfxSettings loadSettings() {
    loadState();
    return cachedSettings == null ? new GfxSettings() : cachedSettings.copy();
  }

  /** Auto stops by itself after this much in-world play (counted across launches). */
  public static final long AUTO_LIMIT_SECONDS = 10 * 60;
  public static final String AUTO_DONE = "Auto (finished)";
  private static long autoSeconds;
  private static boolean shadersByPlayer;
  private static boolean restore;

  static long autoSeconds() { loadState(); return autoSeconds; }

  /** One more second of Auto play; written to disk once a minute. */
  static void addAutoSecond() {
    loadState();
    autoSeconds++;
    if (autoSeconds % 60 == 0) save(mode(), cachedSettings == null ? new GfxSettings() : cachedSettings);
  }

  /** Time is up: keep the tuned settings, stop changing anything. */
  static void finishAuto() { save(AUTO_DONE, loadSettings()); }

  static synchronized void save(String mode, GfxSettings s) {
    cachedMode = mode;
    cachedSettings = s.copy();
    List<String> out = new ArrayList<>();
    out.add("mode=" + mode);
    out.add("# Auto Settings Adjuster: your mode, tuned settings and locks. Delete this file to run Auto again from the start.");
    out.add("autoSeconds=" + autoSeconds);
    out.add("shadersByPlayer=" + shadersByPlayer);
    out.add("locked=" + String.join(",", locked));
    out.add("game=" + gameId);
    if (restore) out.add("restore=true");
    if (falseCloudLock) out.add("falseCloudLock=true");
    if (cloudsLeft) out.add("cloudsLeft=true");
    if (simulationGiven > 0) out.add("simulationGiven=" + simulationGiven);
    for (Map.Entry<String, String> e : s.toMap().entrySet()) out.add(e.getKey() + "=" + e.getValue());
    try { ConfigEdit.writeAtomic(stateFile(), String.join(System.lineSeparator(), out) + System.lineSeparator()); } catch (Exception ignored) {}
  }

  public static List<String> applyPreset(Preset p) {
    synchronized (PerformancePresets.class) { loadState(); locked.clear(); }
    GfxSettings s = p.settings();
    if (!s.shaderPack.isEmpty()) ShaderPicker.unlockPack(); // this preset names its own shader pack: the player's pick gives way
    List<String> problems = apply(s);
    save(p.label, s);
    return problems;
  }

  /** First launch: tune every setting for this PC (shaders start off), then the FPS tuner refines it in-game. */
  public static List<String> applySmart(Detection d) { return applySmart(d, false); }

  /**
   * @param keepShaders true when the player pressed Auto in the menu: their current shader choice stays,
   *                    and the tuner will not switch shaders (they decided). First launch passes false.
   */
  public static List<String> applySmart(Detection d, boolean keepShaders) {
    if (keepShaders) lockChangesOfAMomentAgo();
    GfxSettings s = d.tuned().copy();
    // a shader pack the player picked by hand is locked: Auto changes neither the pack nor whether shaders are on
    Boolean live = keepShaders || ShaderPicker.playerPack() ? irisShadersOn() : null;
    if (live != null) s.shaders = live;
    List<String> problems = apply(s);
    syncFromLive(s);
    autoSeconds = 0; // a fresh 10 minutes of tuning
    shadersByPlayer = live != null && live;
    save("Auto", s);
    FpsTuner.LOG.info("Auto applied for {} ({} GB VRAM, {} threads, {} GB for Minecraft, {}x{} @ {} Hz){}: {}",
        d.gpu(), Math.round(d.vramGb()), d.threads(), Math.round(d.gameRamGb()), d.width(), d.height(), d.refreshRate(),
        d.notes().isEmpty() ? "" : " [" + String.join("; ", d.notes()) + "]", String.join(" | ", s.summary()));
    return problems;
  }

  /** Used by the FPS tuner: keep Auto mode, store the adjusted settings. */
  static List<String> applyTuned(GfxSettings s) {
    List<String> problems = apply(s);
    syncFromLive(s);
    save("Auto", s);
    return problems;
  }

  /**
   * Store what the game really ended up with (an option can clamp a value, a shader pack can fail to load),
   * so the manual-change check never mistakes that for the player changing something.
   */
  private static void syncFromLive(GfxSettings s) {
    try {
      Options o = Minecraft.getInstance().options;
      s.renderDistance = o.renderDistance().get();
      s.simulationDistance = o.simulationDistance().get();
      s.graphics = o.graphicsMode().get().name();
      s.particles = o.particles().get().name();
      if (!dhTurnsCloudsOff()) s.clouds = o.cloudStatus().get().name();
      s.entityDistance = o.entityDistanceScaling().get();
      s.biomeBlend = o.biomeBlendRadius().get();
    } catch (Throwable ignored) {}
    Boolean shaders = irisShadersOn();
    if (shaders != null) s.shaders = shaders;
  }

  // Distant Horizons turns the game's own clouds off in every session, as they would be drawn over its far terrain (its
  // setting overrideVanillaGraphicsSettings, on by default). It does so at the first picture of a world and does not
  // save it, so the title screen still shows Minecraft's default. Neither value says anything about Auto or the player:
  // the game's cloud setting is not read at all then. The clouds of other mods follow the setting of the current mode.
  private static Boolean dhTurnsCloudsOff;

  static synchronized boolean dhTurnsCloudsOff() {
    if (dhTurnsCloudsOff == null) dhTurnsCloudsOff = Support.dhTurnsCloudsOff(FMLPaths.CONFIGDIR.get());
    return dhTurnsCloudsOff;
  }

  /** Kept in the state file: the game's clouds were not looked after, as Distant Horizons had them. */
  private static boolean cloudsLeft;

  /**
   * Distant Horizons no longer has the game's clouds (removed, or that setting is off): whatever they are at now is
   * Minecraft's or Distant Horizons' value, so they get the saved one before anything is compared with it. True when
   * there is something new to save.
   */
  private static boolean lookAfterCloudsAgain(GfxSettings saved) {
    if (dhTurnsCloudsOff() == cloudsLeft) return false;
    cloudsLeft = !cloudsLeft;
    if (!cloudsLeft) try {
      Options o = Minecraft.getInstance().options;
      if (setIfDifferent(o.cloudStatus(), CloudStatus.valueOf(saved.clouds))) o.save();
    } catch (Throwable t) { FpsTuner.LOG.debug("Clouds not set: {}", t.toString()); }
    return true;
  }

  /** The simulation distance the game last got from Auto (kept in the state file); 0 when that is not known. */
  private static int simulationGiven;

  /** Kept in the state file: the first start after an update may stop before the title screen. */
  private static boolean falseCloudLock;

  /** Up to 1.0.1 Auto took clouds that Distant Horizons had turned off for the player's choice: once, Auto has them back. */
  static synchronized List<String> undoFalseCloudLock() {
    if (!falseCloudLock) return List.of();
    falseCloudLock = false;
    if (locked.remove("clouds")) return giveBack(java.util.Set.of("clouds"));
    save(mode(), loadSettings());
    return List.of();
  }

  /** The player picked their own settings: stop Auto for good (until they press Auto again). */
  static void switchToCustom() { save("Custom", loadSettings()); }

  /**
   * The player toggled shaders themselves: keep Auto running, remember their choice, and never let the
   * tuner switch shaders again (until they press Auto in the Presets menu). Returns true if it changed.
   */
  static boolean syncPlayerShaders() {
    Boolean live = irisShadersOn();
    if (live == null) return false;
    GfxSettings s = loadSettings();
    if (s.shaders == live) return false;
    s.shaders = live;
    shadersByPlayer = true;
    save(mode(), s);
    return true;
  }

  static boolean shadersByPlayer() { loadState(); return shadersByPlayer; }

  /**
   * Runs early on every launch, before the other mods read their configs. Once the player has a mode (Auto or a
   * preset), the other mods' settings are written again for it: a modpack update, a newly installed mod or a change
   * in rules.txt then counts from this launch on. With no mode yet, or in Custom, only the rule that every mode
   * keeps: Create: Atmospherics' distant rain curtains draw as hard grey lines hanging from clouds with shaders,
   * so they follow the shader toggle.
   */
  static void enforceRules() {
    // Iris isn't running yet this early: read its saved toggle
    boolean shaders = false;
    try {
      Path iris = FMLPaths.CONFIGDIR.get().resolve("iris.properties");
      if (Files.exists(iris)) for (String l : Files.readAllLines(iris, StandardCharsets.UTF_8))
        if (l.trim().equals("enableShaders=true")) shaders = true;
    } catch (Exception ignored) {}
    if (hasChosen() && !"Custom".equals(mode())) {
      if (gameId.isEmpty() && isLocked("clouds") && dhTurnsCloudsOff()) falseCloudLock = true;
      if (OptionsReset.happened() || (!gameId.isEmpty() && (!configIsOurs() || modsChanged()))) { restore = true; save(mode(), loadSettings()); }
      List<String> yours = lockModChanges();
      if (!yours.isEmpty()) FpsTuner.LOG.info("Set in another mod's menu, Auto leaves it alone from now on: {}", String.join(", ", yours));
      GfxSettings s = loadSettings();
      s.shaders = shaders;
      List<String> problems = new ArrayList<>();
      Support.applyAtLaunch(s, FMLPaths.CONFIGDIR.get(), problems);
      markConfig();
      if (!problems.isEmpty()) FpsTuner.LOG.warn("Other mods' settings at launch: {}", problems);
      return;
    }
    rainCurtainsForShaders(shaders);
  }

  /** Rain curtains follow the shader toggle: off with shaders, otherwise whatever the preset/Auto chose (Low: off). */
  static void rainCurtainsForShaders(boolean shadersOn) {
    if (!Mods.atmospherics()) return;
    GfxSettings s = hasChosen() ? loadSettings() : new GfxSettings();
    if (!hasChosen()) s.skyExtras = true;
    s.shaders = shadersOn;
    List<String> problems = new ArrayList<>();
    Support.apply(s, FMLPaths.CONFIGDIR.get(), problems, (e, path) -> path.equals("particles.distantRainCurtains"));
    if (!problems.isEmpty()) FpsTuner.LOG.warn("Rain curtains: {}", problems);
  }

  /** Set Iris's pack and its shader switch, save, and reload when that changes what is drawn. */
  static boolean irisSet(String pack, boolean on) {
    try {
      Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
      Object conf = iris.getMethod("getIrisConfig").invoke(null);
      boolean was = (boolean) conf.getClass().getMethod("areShadersEnabled").invoke(conf);
      if (pack != null) {
        conf.getClass().getMethod("setShaderPackName", String.class).invoke(conf, pack);
        ShaderPicker.setByUs(pack);
      }
      conf.getClass().getMethod("setShadersEnabled", boolean.class).invoke(conf, on);
      conf.getClass().getMethod("save").invoke(conf);
      if (on || was) iris.getMethod("reload").invoke(null);
      return true;
    } catch (Throwable t) { FpsTuner.LOG.warn("Could not put the shader pack back: {}", t.toString()); return false; }
  }

  /** Iris's shaderpacks folder, or null without Iris. */
  static java.nio.file.Path irisPackDir() {
    try { return (java.nio.file.Path) Class.forName("net.irisshaders.iris.Iris").getMethod("getShaderpacksDirectory").invoke(null); }
    catch (Throwable t) { return null; }
  }

  /** The shader pack Iris is set to ("" if none), or null without Iris. */
  static String irisPackName() {
    try {
      Object conf = Class.forName("net.irisshaders.iris.Iris").getMethod("getIrisConfig").invoke(null);
      return ((java.util.Optional<?>) conf.getClass().getMethod("getShaderPackName").invoke(conf)).map(Object::toString).orElse("");
    } catch (Throwable t) { return null; }
  }

  /** Point Iris at a pack and save; reload only if shaders are on (a reload compiles the pack). */
  static boolean irisUsePack(String pack) {
    try {
      Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
      Object conf = iris.getMethod("getIrisConfig").invoke(null);
      conf.getClass().getMethod("setShaderPackName", String.class).invoke(conf, pack);
      ShaderPicker.setByUs(pack);
      conf.getClass().getMethod("save").invoke(conf);
      if ((boolean) conf.getClass().getMethod("areShadersEnabled").invoke(conf)) iris.getMethod("reload").invoke(null);
      return true;
    } catch (Throwable t) { FpsTuner.LOG.warn("Could not switch shader pack to {}: {}", pack, t.toString()); return false; }
  }

  /** Iris shader toggle, or null without Iris. */
  static Boolean irisShadersOn() {
    try {
      Object api = Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("getInstance").invoke(null);
      Object conf = api.getClass().getMethod("getConfig").invoke(api);
      return (Boolean) conf.getClass().getMethod("areShadersEnabled").invoke(conf);
    } catch (Throwable t) { return null; }
  }

  // ------------------------------------------------------------------ detection

  public record Detection(GfxSettings tuned, String gpu, boolean mobileGpu, int gpuTier, double vramGb,
                          int threads, double gameRamGb, double systemRamGb, int width, int height, int refreshRate,
                          int mods, List<String> notes) {
    /** The closest preset, for display. */
    public Preset nearest() {
      int rd = tuned.renderDistance;
      return rd <= 6 ? Preset.LOW : rd <= 9 ? Preset.MEDIUM : rd <= 12 ? Preset.HIGH : Preset.ULTRA;
    }
  }

  public static Detection detect() {
    String gpu = "unknown", vendor = "";
    try { gpu = com.mojang.blaze3d.platform.GlUtil.getRenderer(); vendor = com.mojang.blaze3d.platform.GlUtil.getVendor(); } catch (Throwable ignored) {}
    int threads = Runtime.getRuntime().availableProcessors();
    double heap = Runtime.getRuntime().maxMemory() / (1024.0 * 1024 * 1024);
    double sys = -1;
    try {
      java.lang.management.OperatingSystemMXBean os = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
      if (os instanceof com.sun.management.OperatingSystemMXBean sun) sys = sun.getTotalMemorySize() / (1024.0 * 1024 * 1024);
    } catch (Throwable ignored) {}
    double vram = readVramGb(vendor + " " + gpu);

    int width = 0, height = 0, refresh = 60;
    try {
      com.mojang.blaze3d.platform.Window w = Minecraft.getInstance().getWindow();
      width = w.getWidth(); height = w.getHeight();
      com.mojang.blaze3d.platform.Monitor mon = w.findBestMonitor();
      if (mon != null && mon.getCurrentMode() != null) {
        if ((long) mon.getCurrentMode().getWidth() * mon.getCurrentMode().getHeight() > (long) width * height) {
          width = mon.getCurrentMode().getWidth(); height = mon.getCurrentMode().getHeight();
        }
        if (mon.getCurrentMode().getRefreshRate() > 0) refresh = mon.getCurrentMode().getRefreshRate();
      }
    } catch (Throwable ignored) {}

    List<String> notes = new ArrayList<>();
    boolean mobile = HardwareTiers.isMobileGpu(gpu);
    int gpuTier = HardwareTiers.effectiveGpuTier(gpu);
    if (HardwareTiers.laptopPenalty(gpu) && HardwareTiers.gpuTier(gpu) > 0) notes.add("laptop graphics: one step lower");
    // more pixels = more drawing work: trims only the pixel-heavy settings (see SmartTune), for every card
    int res = SmartTune.resLevel((long) width * height);
    if (res == SmartTune.RES_4K) notes.add("4K screen: lighter clouds, leaves, particles and far terrain, shorter view, no shaders");
    else if (res == SmartTune.RES_1440 && gpuTier <= 1) notes.add("1440p screen: clouds, leaves and far-terrain detail one step lighter");
    else if (res == SmartTune.RES_1440 && gpuTier == 2) notes.add("1440p screen: clouds one step lighter");

    int cpuTier = HardwareTiers.cpuTier(threads);
    int mods = Mods.count();
    int ramTier = HardwareTiers.ramTier(heap, sys, mods);

    GfxSettings tuned = SmartTune.build(gpuTier, cpuTier, ramTier, heap, vram, mobile, res);
    return new Detection(tuned, gpu, mobile, gpuTier, vram, threads, heap, sys, width, height, refresh, mods, notes);
  }

  /** Total VRAM via vendor GL extensions (NVIDIA NVX, AMD ATI). -1 if unknown. */
  static double readVramGb(String vendorAndGpu) {
    String v = vendorAndGpu.toUpperCase(java.util.Locale.ROOT);
    try {
      if (v.contains("NVIDIA")) {
        com.mojang.blaze3d.platform.GlStateManager._getError();
        int kb = com.mojang.blaze3d.platform.GlStateManager._getInteger(0x9048); // GPU_MEMORY_INFO_TOTAL_AVAILABLE_MEMORY_NVX
        if (com.mojang.blaze3d.platform.GlStateManager._getError() == 0 && kb > 0) return kb / (1024.0 * 1024);
      } else if (v.contains("AMD") || v.contains("ATI") || v.contains("RADEON")) {
        com.mojang.blaze3d.platform.GlStateManager._getError();
        int kb = com.mojang.blaze3d.platform.GlStateManager._getInteger(0x87FC); // TEXTURE_FREE_MEMORY_ATI (free, close enough at startup)
        if (com.mojang.blaze3d.platform.GlStateManager._getError() == 0 && kb > 0) return kb / (1024.0 * 1024);
      }
    } catch (Throwable ignored) {}
    return -1;
  }

  // ------------------------------------------------------------------ applying

  /**
   * Applies settings, touching ONLY what differs from what is live right now (so a one-setting tuner step
   * changes one thing). No forced world reload: each vanilla option refreshes just what it needs itself.
   * Returns problems (empty if all good).
   */
  public static List<String> apply(GfxSettings s) { return apply(s, false); }

  /** Never more than the render distance, and never below Minecraft's own minimum: for that it would take its default, 12. */
  private static int simulationInGame(GfxSettings s) { return Math.max(5, Math.min(s.simulationDistance, s.renderDistance)); }

  private static List<String> apply(GfxSettings s, boolean locksFromSaved) {
    s.applyFloors(); // never so low that entities or spell particles vanish or Distant Horizons breaks
    respectLocks(s, locksFromSaved); // ...but a setting the player locked stays exactly as they set it
    List<String> problems = new ArrayList<>();
    Minecraft mc = Minecraft.getInstance();
    Path cfg = FMLPaths.CONFIGDIR.get();

    try {
      Options o = mc.options;
      boolean changed = false;
      changed |= setIfDifferent(o.renderDistance(), s.renderDistance);
      changed |= setIfDifferent(o.simulationDistance(), isLocked("simulationDistance") ? s.simulationDistance : simulationInGame(s));
      simulationGiven = o.simulationDistance().get();
      changed |= setIfDifferent(o.graphicsMode(), GraphicsStatus.valueOf(s.graphics));
      changed |= setIfDifferent(o.particles(), ParticleStatus.valueOf(s.particles));
      cloudsLeft = dhTurnsCloudsOff();
      if (!cloudsLeft) changed |= setIfDifferent(o.cloudStatus(), CloudStatus.valueOf(s.clouds));
      changed |= setIfDifferent(o.entityDistanceScaling(), s.entityDistance);
      changed |= setIfDifferent(o.biomeBlendRadius(), s.biomeBlend);
      if (changed) o.save();
    } catch (Throwable t) { problems.add("video settings: " + t.getMessage()); }

    try {
      Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
      Object conf = iris.getMethod("getIrisConfig").invoke(null);
      boolean on = (boolean) conf.getClass().getMethod("areShadersEnabled").invoke(conf);
      java.nio.file.Path packs = (java.nio.file.Path) iris.getMethod("getShaderpacksDirectory").invoke(null);
      String cur = ((java.util.Optional<?>) conf.getClass().getMethod("getShaderPackName").invoke(conf)).map(Object::toString).orElse("");
      String want = null;
      if (s.shaders) {
        // the pack this preset names when it is installed, else the one the player already uses; with no shader pack
        // at all, shaders stay off (turning them on would only show the game without shaders anyway)
        want = findShaderPack(packs, s.shaderPack);
        if (want == null && !cur.isEmpty() && packs != null && Files.exists(packs.resolve(cur))) want = cur;
        if (want == null) want = findShaderPack(packs, String.join("|", ShaderPicker.LADDER));
        if (want == null) want = anyShaderPack(packs);
        if (want == null) s.shaders = false;
      }
      boolean packChange = want != null && !want.equals(cur);
      if (packChange || on != s.shaders) {
        if (packChange) {
          conf.getClass().getMethod("setShaderPackName", String.class).invoke(conf, want);
          ShaderPicker.setByUs(want); // so the picker does not take this for the player's own choice
        }
        conf.getClass().getMethod("setShadersEnabled", boolean.class).invoke(conf, s.shaders);
        conf.getClass().getMethod("save").invoke(conf);
        iris.getMethod("reload").invoke(null);
      }
    } catch (ClassNotFoundException noIris) {
      s.shaders = false; // without Iris nothing draws shaders
    } catch (Throwable t) { problems.add("shaders: " + t.getMessage()); }

    // every other installed mod Auto knows, each only when it is installed (see Support)
    Support.applyAll(s, cfg, problems);
    markConfig();
    return problems;
  }

  /** Some shader pack in the folder (newest name first), or null when there is none. */
  static String anyShaderPack(java.nio.file.Path dir) {
    if (dir == null) return null;
    try (var files = Files.list(dir)) {
      return files.filter(p -> Files.isDirectory(p) || p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".zip"))
          .map(p -> p.getFileName().toString()).max(String::compareTo).orElse(null);
    } catch (Exception e) { return null; }
  }

  /**
   * Newest file in shaderpacks whose name starts with the prefix (e.g. "BSL"), or null. "" means keep the current pack.
   * A Euphoria Patches version of the pack (made by the Euphoria Patcher mod) is preferred over the plain one.
   */
  static String findShaderPack(java.nio.file.Path dir, String prefixes) {
    if (prefixes == null || prefixes.isEmpty() || dir == null) return null;
    for (String prefix : prefixes.split("\\|")) { // alternatives in order of preference
      String found = findShaderPackWithPrefix(dir, prefix.trim());
      if (found != null) return found;
    }
    return null;
  }

  private static String findShaderPackWithPrefix(java.nio.file.Path dir, String prefix) {
    if (prefix.isEmpty()) return null;
    try (var files = Files.list(dir)) {
      java.util.List<String> matches = files.map(p -> p.getFileName().toString())
          .filter(n -> n.toLowerCase(java.util.Locale.ROOT).startsWith(prefix.toLowerCase(java.util.Locale.ROOT)))
          .filter(n -> !n.toLowerCase(java.util.Locale.ROOT).endsWith(".txt")) // a pack's Iris settings file, not the pack
          .toList();
      return matches.stream().filter(n -> n.toLowerCase(java.util.Locale.ROOT).contains("euphoria")).max(String::compareTo)
          .or(() -> matches.stream().max(String::compareTo)).orElse(null);
    } catch (Exception e) { return null; }
  }

  private static <T> boolean setIfDifferent(net.minecraft.client.OptionInstance<T> opt, T value) {
    T before = opt.get();
    if (java.util.Objects.equals(before, value)) return false;
    opt.set(value);
    return !java.util.Objects.equals(before, opt.get());
  }

}
