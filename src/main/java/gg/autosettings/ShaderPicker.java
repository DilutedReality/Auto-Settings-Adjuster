package gg.autosettings;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Auto picks the shader pack by performance, so an older PC never ends up on a heavy pack by accident.
 *
 *  - Ladder, lightest to heaviest: MakeUp - Ultra Fast, Complementary Reimagined, Complementary Unbound (any other pack stays available in the shader menu)
 *    (only the packs that are installed count; a Euphoria Patches version is preferred).
 *  - At startup, while shaders are off, Iris is pointed at the lightest pack (or the one this PC already proved it
 *    can run), so pressing K never compiles Unbound on a weak PC.
 *  - Whenever shaders are on (turned on at any time, also after Auto started or finished): after the pack has warmed
 *    up, it measures FPS. Far above the goal -> one pack heavier; far below -> one pack lighter. It stops after
 *    stepping back down, at either end of the ladder, or after a few switches. Switches wait for a calm moment.
 *  - Only while Auto runs or has finished. A pack the player picks themselves in the shader menu is kept, and the
 *    picker stays out of the way until they press Auto again.
 */
@EventBusSubscriber(modid = AutoSettings.MOD_ID, value = Dist.CLIENT)
public final class ShaderPicker {
  /** An unexpected error stops the shader picker for this launch (logged once) instead of the game. */
  private static volatile boolean failed;

  private static void stop(Throwable t) {
    failed = true;
    FpsTuner.LOG.error("Auto's shader picker stopped after an error; the game and the presets are not affected", t);
  }

  static final String[] LADDER = {"MakeUp", "ComplementaryReimagined", "ComplementaryUnbound"};
  /** Well-known packs Auto may move away from at startup (BSL is not on the ladder: it stays the player's pick). */
  private static final String[] KNOWN = {"MakeUp", "BSL", "ComplementaryReimagined", "ComplementaryUnbound"};

  private static final long WARMUP_NS = 25_000_000_000L; // the pack compiles and settles after a switch
  private static final long SAMPLE_NS = 12_000_000_000L;
  private static final double UP_AVG = 1.35, UP_LOW = 0.8;     // far above the goal: try the next heavier pack
  private static final double DOWN_AVG = 0.7, DOWN_LOW = 0.45; // far below: go back one pack
  private static final int MAX_SWITCHES = 4;
  private static final int STILL_TICKS = 60;

  private static boolean started, wasOn, active, steppedUp, steppedDown, manual, stateRead;
  private static Boolean curtainsFor; // shader state the rain curtains were last set for
  private static int switches;
  private static String lastSetByUs;
  private static String pendingPack, pendingWhy;
  private static long lastFrame, preFrame, warmLeft, sampled;
  private static int count, stillTicks;
  private static final float[] frameMs = new float[20000], workMs = new float[20000];
  private static double lx, ly, lz;
  private static float lyaw, lpitch;

  private ShaderPicker() {}

  /** True while it is trying packs: the FPS tuner waits so the two don't measure each other's changes. */
  static boolean busy() { return active; }

  /** The player picked a shader pack by hand: Auto leaves it alone until it is unlocked on the Presets page. */
  static boolean playerPack() { read(); return manual; }

  /** Presets page (the lock button, or a preset that names its own pack): the shader pack is Auto's again. */
  static void unlockPack() {
    read();
    manual = false;
    writeState(null, false);
    active = false;
    pendingPack = null;
    switches = 0;
    started = false; // re-runs the startup check (lightest pack while shaders are off)
  }

  /** A pack switch made by the pack's own code (a preset, the picker): not the player's doing. */
  static void setByUs(String pack) { lastSetByUs = pack; }

  /** Pressing Auto in the Presets menu: pick again, unless the player chose the pack (that stays until unlocked). */
  static void reset() {
    if (playerPack()) { active = false; pendingPack = null; switches = 0; started = false; return; }
    writeState(null, false);
    active = false;
    pendingPack = null;
    switches = 0;
    started = false; // re-runs the startup check (lightest pack while shaders are off)
  }

  // ------------------------------------------------------------------ installed ladder

  /**
   * Installed packs from the ladder, lightest first. A pack and its Euphoria Patches version are separate steps
   * (the plain one first): Euphoria's extra features cost a bit more, so a PC can settle on either.
   */
  static List<String> installed() {
    List<String> out = new ArrayList<>();
    Path dir = PerformancePresets.irisPackDir();
    if (dir == null) return out;
    List<String> names = new ArrayList<>();
    try (var files = Files.list(dir)) { files.forEach(p -> names.add(p.getFileName().toString())); } catch (Exception e) { return out; }
    names.removeIf(n -> n.toLowerCase(java.util.Locale.ROOT).endsWith(".txt")); // Iris settings files, not packs
    for (String prefix : LADDER) {
      String pre = prefix.toLowerCase(java.util.Locale.ROOT);
      String plain = null, euphoria = null;
      for (String n : names) {
        String l = n.toLowerCase(java.util.Locale.ROOT);
        if (!l.startsWith(pre)) continue;
        if (l.contains("euphoria")) { if (euphoria == null || n.compareTo(euphoria) > 0) euphoria = n; }
        else if (plain == null || n.compareTo(plain) > 0) plain = n;
      }
      if (plain != null) out.add(plain);
      if (euphoria != null) out.add(euphoria);
    }
    return out;
  }

  // ------------------------------------------------------------------ watching (every tick)

  @SubscribeEvent
  public static void onTick(ClientTickEvent.Post event) {
    if (failed) return;
    try { tick(); } catch (Throwable t) { stop(t); }
  }

  private static void tick() {
    Minecraft mc = Minecraft.getInstance();
    Boolean on = PerformancePresets.irisShadersOn();
    if (on == null) return; // no Iris
    // the player picked a pack themselves in the shader menu (in any mode): that's theirs now
    String now = PerformancePresets.irisPackName();
    if (lastSetByUs == null) { // first tick of this launch
      read();
      // Iris has no pack set, or the config folder is a modpack's with another choice in it than this game had
      boolean replaced = PerformancePresets.needsRestore() && seenPack != null && seenOn != null && (!seenPack.equals(now) || seenOn != on);
      if (now != null && (now.isEmpty() || replaced) && putBack(now, on)) {
        now = PerformancePresets.irisPackName();
        on = Boolean.TRUE.equals(PerformancePresets.irisShadersOn());
      }
      lastSetByUs = now;
    } else if (now != null && !now.equals(lastSetByUs) && pendingPack == null) {
      if (!manual) FpsTuner.LOG.info("Player chose shader pack {} - Auto leaves it alone until it is unlocked in Presets", now);
      manual = true;
      active = false;
      writeState(now, true);
      lastSetByUs = now;
    }
    if (curtainsFor == null || curtainsFor != on) { PerformancePresets.rainCurtainsForShaders(on); curtainsFor = on; }
    // remember what Iris uses, in case a modpack update replaces the config folder with Iris's settings in it
    if (now != null && !now.isEmpty() && (!now.equals(seenPack) || seenOn == null || seenOn != on)) {
      seenPack = now;
      seenOn = on;
      writeState(proven, manual);
    }
    if (!PerformancePresets.isAutoFamily()) { active = false; pendingPack = null; wasOn = on; started = false; return; }

    if (!started) { // once per launch (and after Auto is pressed again)
      started = true;
      read();
      if (!on && !manual) pointAtStart(proven);
      wasOn = on;
      lastSetByUs = PerformancePresets.irisPackName();
      if (on && !manual) begin(mc, "shaders are on");
      return;
    }


    if (on && !wasOn && !manual) begin(mc, "shaders turned on");
    if (!on && wasOn) { active = false; pendingPack = null; }
    wasOn = on;

    LocalPlayer p = mc.player;
    if (p != null) trackStillness(mc, p);
    if (pendingPack != null && mc.level != null
        && (mc.screen instanceof PauseScreen || mc.screen instanceof AbstractContainerScreen<?> || (mc.screen == null && stillTicks >= STILL_TICKS))) {
      switchTo(mc, pendingPack, pendingWhy);
    }
  }

  /**
   * Iris has no shader pack set although this game had one, or not the one it had: its settings file is gone or a
   * modpack's (an update replaces the config folder). Puts back the pack and the on/off switch from the last time.
   * Returns true if something changed.
   */
  private static boolean putBack(String now, boolean on) {
    if (!PerformancePresets.hasChosen() && seenPack == null) return false; // a new game: nothing to put back
    GfxSettings saved = PerformancePresets.loadSettings();
    Path dir = PerformancePresets.irisPackDir();
    String want = seenPack != null ? seenPack : proven;
    if (want == null) want = PerformancePresets.findShaderPack(dir, saved.shaderPack);
    if (want != null && (dir == null || !Files.exists(dir.resolve(want)))) { // a newer version of the same pack
      List<String> packs = installed();
      int i = isLadderPack(want) ? indexOf(packs, want) : -1;
      want = i >= 0 ? packs.get(i) : null;
    }
    // before 1.0.2 nothing noted a press of K on a preset: the preset's own choice is the best guess, once
    boolean wantOn = seenOn != null ? seenOn : PerformancePresets.hasChosen() ? saved.shaders : on;
    if (want == null && !now.isEmpty()) return false; // the pack this game had is gone: the new one stays
    if (want == null && wantOn && !installed().isEmpty()) want = installed().get(0); // shaders were on, with a pack nobody noted
    if (want == null && wantOn == on) return false;
    if (!PerformancePresets.irisSet(want, wantOn && want != null)) return false;
    FpsTuner.LOG.info("Iris' settings were gone or a modpack's: shader pack {} is back, shaders {}", want == null ? "(none)" : want, wantOn && want != null ? "on" : "off");
    return true;
  }

  /** Startup with shaders off: the pack this PC already proved it can run, else the lightest one. */
  private static void pointAtStart(String proven) {
    List<String> packs = installed();
    if (packs.isEmpty()) return;
    String want = proven != null && packs.contains(proven) ? proven : packs.get(0);
    String cur = PerformancePresets.irisPackName();
    if (cur != null && !cur.equals(want) && (cur.isEmpty() || indexOf(packs, cur) != -1 || isLadderPack(cur))) {
      if (PerformancePresets.irisUsePack(want)) FpsTuner.LOG.info("Shaders are off: set the shader pack to {} so turning them on never starts on a heavy pack", want);
    }
  }

  private static void begin(Minecraft mc, String why) {
    List<String> packs = installed();
    String cur = PerformancePresets.irisPackName();
    if (packs.size() < 2 || cur == null || indexOf(packs, cur) == -1) { active = false; return; } // nothing to choose, or a pack outside the ladder
    active = true;
    steppedUp = false;
    steppedDown = false;
    switches = 0;
    pendingPack = null;
    restartMeasuring();
    FpsTuner.LOG.info("Shader picker: {} on {} - measuring before trying a heavier or lighter pack", why, cur);
  }

  // ------------------------------------------------------------------ measuring (every frame)

  @SubscribeEvent
  public static void onFramePre(RenderFrameEvent.Pre event) { preFrame = System.nanoTime(); }

  @SubscribeEvent
  public static void onFrame(RenderFrameEvent.Post event) {
    if (failed) return;
    try { frame(); } catch (Throwable t) { stop(t); }
  }

  private static void frame() {
    long now = System.nanoTime();
    long dt = lastFrame == 0 ? 0 : now - lastFrame;
    lastFrame = now;
    if (!active || pendingPack != null) return;
    Minecraft mc = Minecraft.getInstance();
    if (mc.level == null || mc.player == null || mc.screen != null || mc.isPaused() || !mc.isWindowActive()) return;
    if (dt <= 0 || dt > 1_000_000_000L) return;
    if (warmLeft > 0) { warmLeft -= dt; return; }
    if (count < frameMs.length) {
      workMs[count] = preFrame == 0 ? 0f : Math.max(0, now - preFrame) / 1_000_000f;
      frameMs[count++] = dt / 1_000_000f;
    }
    sampled += dt;
    if (sampled >= SAMPLE_NS) evaluate(mc);
  }

  private static void evaluate(Minecraft mc) {
    float[] f = Arrays.copyOf(frameMs, count);
    float[] w = Arrays.copyOf(workMs, count);
    int n = count;
    count = 0;
    sampled = 0;
    if (n < 30) return;
    double total = 0, workTotal = 0;
    for (float v : f) total += v;
    for (float v : w) workTotal += v;
    double avgFps = n / (total / 1000.0);
    double avgWork = workTotal / n;
    Arrays.sort(f);
    int worst = Math.max(1, n / 100);
    double worstMs = 0;
    for (int i = n - worst; i < n; i++) worstMs += f[i];
    double lowFps = 1000.0 / (worstMs / worst);

    int target = FpsTuner.target(mc);
    int cap = FpsTuner.cap(mc);
    double budget = cap > 0 ? 1000.0 / cap : 0;
    boolean idleUnderCap = cap > 0 && cap < target * UP_AVG && avgFps >= cap * 0.95 && lowFps >= cap * 0.85 && avgWork <= budget * 0.55;
    boolean wayOver = (avgFps >= target * UP_AVG && lowFps >= target * UP_LOW) || idleUnderCap;
    boolean wayUnder = avgFps < target * DOWN_AVG || lowFps < target * DOWN_LOW;

    List<String> packs = installed();
    String cur = PerformancePresets.irisPackName();
    int i = cur == null ? -1 : indexOf(packs, cur);
    FpsTuner.LOG.info(String.format("Shader picker on %s: avg %.0f, 1%% low %.0f, target %d, frame work %.1f ms",
        cur, avgFps, lowFps, target, avgWork));
    if (i == -1) { active = false; return; }

    if (wayUnder && i > 0) {
      pendingPack = packs.get(i - 1);
      pendingWhy = String.format("%.0f FPS, too heavy for this PC", avgFps);
      if (steppedUp) active = false; // stepped up, then too heavy: the pack below is the right one, stop
      steppedDown = true;
      return;
    }
    if (wayOver && !steppedDown && i < packs.size() - 1 && switches < MAX_SWITCHES) {
      pendingPack = packs.get(i + 1);
      pendingWhy = idleUnderCap ? String.format("steady at your %d FPS cap with room to spare", cap)
          : String.format("%.0f FPS, lots of room", avgFps);
      steppedUp = true;
      return;
    }
    // this pack fits: remember it for next launch and stop
    active = false;
    writeState(cur, false);
    FpsTuner.LOG.info("Shader picker settled on {}", cur);
  }

  private static void switchTo(Minecraft mc, String pack, String why) {
    pendingPack = null;
    switches++;
    lastSetByUs = pack;
    boolean ok = PerformancePresets.irisUsePack(pack);
    FpsTuner.rewarm(); // the FPS tuner's numbers from the old pack no longer apply
    FpsTuner.LOG.info("Shader picker switched to {} ({}){}", pack, why, ok ? "" : " - failed");
    toast(mc, "Shaders: " + prettyName(pack), why);
    if (!ok || switches >= MAX_SWITCHES) { active = false; writeState(pack, false); return; }
    if (active) restartMeasuring(); else writeState(pack, false);
  }

  private static void restartMeasuring() {
    warmLeft = WARMUP_NS;
    count = 0;
    sampled = 0;
  }

  // ------------------------------------------------------------------ helpers

  /** Ladder position of a pack: exact name, or the same pack family (e.g. plain Unbound when a Euphoria version exists). */
  private static int indexOf(List<String> packs, String name) {
    for (int i = 0; i < packs.size(); i++) if (packs.get(i).equals(name)) return i;
    String l = name.toLowerCase(java.util.Locale.ROOT);
    for (String prefix : LADDER) {
      String p = prefix.toLowerCase(java.util.Locale.ROOT);
      if (!l.startsWith(p)) continue;
      for (int i = 0; i < packs.size(); i++) if (packs.get(i).toLowerCase(java.util.Locale.ROOT).startsWith(p)) return i;
    }
    return -1;
  }

  private static boolean isLadderPack(String name) {
    String l = name.toLowerCase(java.util.Locale.ROOT);
    for (String p : KNOWN) if (l.startsWith(p.toLowerCase(java.util.Locale.ROOT))) return true;
    return false;
  }

  static String prettyName(String pack) {
    String l = pack.toLowerCase(java.util.Locale.ROOT);
    String base = l.startsWith("makeup") ? "MakeUp Ultra Fast" : l.startsWith("bsl") ? "BSL"
        : l.startsWith("complementaryreimagined") ? "Complementary Reimagined"
        : l.startsWith("complementaryunbound") ? "Complementary Unbound" : pack;
    return l.contains("euphoria") ? base + " + Euphoria" : base;
  }

  private static void trackStillness(Minecraft mc, LocalPlayer p) {
    double dx = p.getX() - lx, dy = p.getY() - ly, dz = p.getZ() - lz;
    boolean still = dx * dx + dy * dy + dz * dz < 0.0025
        && Math.abs(p.getYRot() - lyaw) < 1.5f && Math.abs(p.getXRot() - lpitch) < 1.5f
        && p.hurtTime == 0 && !p.swinging && !p.isUsingItem()
        && !mc.options.keyAttack.isDown() && !mc.options.keyUse.isDown();
    stillTicks = still ? stillTicks + 1 : 0;
    lx = p.getX(); ly = p.getY(); lz = p.getZ();
    lyaw = p.getYRot(); lpitch = p.getXRot();
  }

  private static void toast(Minecraft mc, String title, String body) {
    SystemToast.addOrUpdate(mc.getToasts(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
        Component.literal(title), Component.literal(body));
  }

  // per-PC memory: the pack this PC settled on, and whether the player picked one themselves
  private static Path stateFile() { return FMLPaths.GAMEDIR.get().resolve(AutoSettings.MOD_ID + "-shaders.txt"); }

  private static String proven;    // the pack this PC settled on (or the player's), null = none yet
  private static String seenPack;  // the pack Iris had last
  private static Boolean seenOn;   // and whether shaders were on

  private static void read() {
    if (stateRead) return;
    stateRead = true;
    try {
      if (Files.exists(stateFile())) for (String line : Files.readAllLines(stateFile(), StandardCharsets.UTF_8)) {
        if (line.startsWith("pack=")) proven = blankToNull(line.substring(5));
        if (line.startsWith("playerChose=")) manual = manual || Boolean.parseBoolean(line.substring(12).trim());
        if (line.startsWith("lastPack=")) seenPack = blankToNull(line.substring(9));
        if (line.startsWith("lastOn=") && !line.substring(7).isBlank()) seenOn = Boolean.parseBoolean(line.substring(7).trim());
      }
    } catch (Exception ignored) {}
  }

  private static String blankToNull(String s) { return s.isBlank() ? null : s.trim(); }

  private static void writeState(String pack, boolean playerChose) {
    read();
    proven = pack;
    try {
      Files.write(stateFile(), List.of("# Auto's shader pick for this PC (delete to pick again)",
          "pack=" + (pack == null ? "" : pack), "playerChose=" + playerChose,
          "# what Iris used last, in case its settings file gets lost",
          "lastPack=" + (seenPack == null ? "" : seenPack), "lastOn=" + (seenOn == null ? "" : seenOn)), StandardCharsets.UTF_8);
    } catch (Exception ignored) {}
  }
}
