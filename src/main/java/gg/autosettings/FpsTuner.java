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
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

import java.util.Arrays;

/**
 * Auto mode only: measures real frame times in-world. If the game misses the target (90 FPS, or the
 * monitor/limit cap if lower) or stutters (1% lows under 65% of the target), it lowers ONE setting:
 * low average -> the frame-rate ladder, bad 1% lows -> the stutter ladder.
 *
 * Polite by design:
 *  - in the first 30 s of measuring, if the PC is far above the goal (1.5x the target, steady 1% lows), it raises
 *    ONE setting per 10 s check instead: Distant Horizons first (next launch, up to 384 / 512 chunks), then render
 *    distance, particles, clouds, biome blend, entities. Never simulation distance or shaders;
 *    with VSync or an FPS cap, "far above" means holding the cap while frames only need half their time slot;
 *  - a setting the player changes themselves is locked: Auto skips it and keeps tuning the rest;
 *  - a change only touches the one setting (PerformancePresets.apply only writes what differs);
 *  - a change is held back until the player opens a menu/inventory or stands still for 3 seconds,
 *    so it never hitches mid-fight or mid-flight;
 *  - one popup per applied change, none for measuring.
 */
@EventBusSubscriber(modid = AutoSettings.MOD_ID, value = Dist.CLIENT)
public final class FpsTuner {
  /** An unexpected error stops the tuner for this launch (logged once) instead of the game. */
  private static volatile boolean failed;

  private static void stop(Throwable t) {
    failed = true;
    LOG.error("Auto's frame-rate tuning stopped after an error; the game and the presets are not affected", t);
  }

  /** Goes to logs/latest.log (System.out.printf did not). */
  public static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("auto_settings_adjuster");
  /** The goal players should see. */
  public static final int TARGET_FPS = 90;
  /** Tune ~20% above the goal, so a sudden heavy moment (big storm, explosion, airship crash) still stays near 90. */
  public static final double HEADROOM = 1.2;
  private static final double LOW_RATIO = 0.65;
  private static final long WARMUP_NS = 45_000_000_000L;
  private static final long REWARM_NS = 20_000_000_000L;
  private static final long SAMPLE_NS = 25_000_000_000L;
  private static final int MAX_STEPS_PER_SESSION = 8;
  private static final int STILL_TICKS = 60; // 3 seconds
  // raising: only in the first 30 s of measuring (three 10 s checks), only when far above the goal
  private static final long RAISE_WINDOW_NS = 30_000_000_000L;
  private static final long RAISE_SAMPLE_NS = 10_000_000_000L;
  private static final double RAISE_AVG = 1.5, RAISE_LOW = 0.9;
  private static long raiseSampled;
  private static boolean raisePhase = true, raisedRestart, pendingRaise;

  private static long lastFrame;
  private static long warmLeft = WARMUP_NS;
  private static long sampled;
  private static final float[] frameMs = new float[20000];
  // how long each frame actually took to build (render start to render end), so headroom still shows when VSync or
  // an FPS cap makes every frame wait: FPS alone says nothing once it sits at the cap
  private static final float[] workMs = new float[20000];
  private static long preFrame;
  private static int count;
  private static int steps;
  private static boolean finished;

  // singleplayer world health during the sample: how often the built-in server could not keep 20 TPS
  private static final double WORLD_LAG_MS = 50.0; // a tick longer than 50 ms = the world falls behind
  private static final double WORLD_LAG_SHARE = 0.25;
  private static int worldTicks, worldLagTicks;
  private static double worldWorstMs;

  // a change waiting for a calm moment
  private static GfxSettings pending;
  private static String pendingWhat, pendingWhy;
  private static boolean pendingRestart;

  // stillness tracking
  private static int stillTicks, tick, playTicks;
  private static double lx, ly, lz;
  private static float lyaw, lpitch;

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
    if (finished || pending != null) return; // nothing to do, or waiting to apply: don't measure
    if (!PerformancePresets.isAuto()) return;
    if (ShaderPicker.busy()) return; // the shader picker is trying packs: measure once it has settled
    Minecraft mc = Minecraft.getInstance();
    if (mc.level == null || mc.player == null || mc.screen != null || mc.isPaused() || !mc.isWindowActive()) return;
    if (dt <= 0 || dt > 1_000_000_000L) return;

    if (warmLeft > 0) { warmLeft -= dt; return; }
    if (count < frameMs.length) {
      workMs[count] = preFrame == 0 ? 0f : Math.max(0, now - preFrame) / 1_000_000f;
      frameMs[count++] = dt / 1_000_000f;
    }
    sampled += dt;
    if (raisePhase) raiseSampled += dt;
    if (sampled < (raisePhase ? RAISE_SAMPLE_NS : SAMPLE_NS)) return;
    evaluate(mc);
  }

  private static void evaluate(Minecraft mc) {
    float[] f = Arrays.copyOf(frameMs, count);
    float[] w = Arrays.copyOf(workMs, count);
    double workTotal = 0;
    for (float v : w) workTotal += v;
    double avgWork = count == 0 ? 0 : workTotal / count;
    Arrays.sort(w);
    double p99Work = count == 0 ? 0 : w[Math.min(count - 1, (int) (count * 0.99))];
    double totalMs = 0;
    for (float v : f) totalMs += v;
    double avgFps = count / (totalMs / 1000.0);
    Arrays.sort(f);
    int worst = Math.max(1, count / 100);
    double worstMs = 0;
    for (int i = count - worst; i < count; i++) worstMs += f[i];
    double lowFps = 1000.0 / (worstMs / worst);
    count = 0;
    sampled = 0;
    double lagShare = worldTicks == 0 ? 0 : (double) worldLagTicks / worldTicks;
    double worldWorst = worldWorstMs;
    worldTicks = 0; worldLagTicks = 0; worldWorstMs = 0;

    int target = target(mc);
    boolean avgOk = avgFps >= target * 0.95;
    boolean lowsOk = lowFps >= target * LOW_RATIO;
    // Measured on a 9850X3D + 4080 SUPER: with the world falling 2-8 s behind, FPS was LOWER with shaders off
    // than on, and lowering clouds did nothing. When the world lags, graphics settings are the wrong lever.
    boolean worldLagging = mc.hasSingleplayerServer() && lagShare >= WORLD_LAG_SHARE;
    LOG.info(String.format("FPS check: avg %.0f, 1%% low %.0f, target %d (%d frames); world tick over 50 ms %.0f%% of the time, worst avg %.0f ms",
        avgFps, lowFps, target, f.length, lagShare * 100, worldWorst));
    if (raisePhase) {
      // capped (VSync / FPS limit): holding the cap with frames that only need half their time slot = room to spare
      int cap = cap(mc);
      double budgetMs = cap > 0 ? 1000.0 / cap : 0;
      boolean holdsCap = cap > 0 && cap < target * RAISE_AVG && avgFps >= cap * 0.95 && lowFps >= cap * 0.85;
      boolean idleUnderCap = holdsCap && avgWork <= budgetMs * 0.5 && p99Work <= budgetMs * 0.8;
      boolean wayOver = !worldLagging && ((avgFps >= target * RAISE_AVG && lowFps >= target * RAISE_LOW) || idleUnderCap);
      LOG.info(String.format("Raise check: frame work avg %.1f ms, 99%% %.1f ms%s", avgWork, p99Work,
          cap > 0 ? String.format(" of a %.1f ms slot (cap %d FPS)", budgetMs, cap) : ""));
      if (raiseSampled >= RAISE_WINDOW_NS || !wayOver) raisePhase = false; // only the first 30 s, only while far above
      if (wayOver) {
        GfxSettings rs = PerformancePresets.loadSettings();
        StringBuilder rwhat = new StringBuilder();
        TuneLadder.raiseBig = avgFps >= target * 2.0 || (idleUnderCap && avgWork <= budgetMs * 0.3);
        try {
          PerformancePresets.Detection d = PerformancePresets.detect();
          TuneLadder.raiseDhCap = d.vramGb() >= 12 && d.gameRamGb() >= 10 ? 512 : 384;
        } catch (Throwable t) { TuneLadder.raiseDhCap = 384; }
        java.util.List<TuneLadder.Step> raise = TuneLadder.RAISE.stream()
            .filter(st -> !PerformancePresets.isStepLocked(st.name()))
            .filter(st -> !raisedRestart || !st.needsRestart()).toList();
        TuneLadder.Step up = TuneLadder.next(raise, rs, rwhat);
        if (up != null) {
          pending = rs;
          pendingWhat = rwhat.toString();
          pendingRestart = up.needsRestart();
          pendingRaise = true;
          pendingWhy = idleUnderCap ? String.format("steady at your %d FPS cap with room to spare", cap)
              : String.format("%.0f FPS, well above %d", avgFps, target);
          stillTicks = 0;
          LOG.info("Chose raise: {} ({}){} - waiting for a menu or standing still", pendingWhat, pendingWhy,
              pendingRestart ? ", applies next launch" : "");
          return;
        }
        raisePhase = false; // everything already at the top
      }
    }
    if (avgOk && lowsOk) { finished = true; LOG.info("Targets met, no changes needed this session"); return; }
    int held = !avgOk ? heldByOutsideLimit(avgFps, lowFps) : 0;
    if (held > 0) {
      finished = true;
      LOG.info(String.format("Steady at %.0f FPS, right at a common %d FPS limit: something outside the game (a laptop's"
          + " battery saver, a driver frame limit) holds it there, and plainer settings would not make it faster."
          + " Nothing changed this session", avgFps, held));
      return;
    }

    GfxSettings s = PerformancePresets.loadSettings();
    StringBuilder what = new StringBuilder();
    // on a server, simulation distance is decided by the server, so lowering ours would do nothing
    boolean sp = mc.hasSingleplayerServer();
    // once the player picked shaders on/off themselves, Auto never switches them
    boolean keepShaders = PerformancePresets.shadersByPlayer() || ShaderPicker.playerPack();
    java.util.List<TuneLadder.Step> stutter = TuneLadder.STUTTER.stream()
        .filter(st -> !PerformancePresets.isStepLocked(st.name()))
        .filter(st -> sp || !st.name().equals("simulation"))
        .filter(st -> !keepShaders || !st.name().equals("shaders")).toList();
    java.util.List<TuneLadder.Step> fps = TuneLadder.FPS.stream()
        .filter(st -> !PerformancePresets.isStepLocked(st.name()))
        .filter(st -> !keepShaders || !st.name().equals("shaders")).toList();
    String ladder;
    TuneLadder.Step step;
    if (worldLagging) {
      // the world can't keep up: lighten the simulation, never the graphics
      ladder = "world";
      step = TuneLadder.next(TuneLadder.WORLD.stream().filter(st -> !PerformancePresets.isStepLocked(st.name())).toList(), s, what);
      if (step == null) { ladder = "stutter"; step = TuneLadder.next(stutter, s, what); }
    } else {
      ladder = avgOk ? "stutter" : "frame-rate";
      step = TuneLadder.next(avgOk ? stutter : fps, s, what);
      if (step == null) { ladder = avgOk ? "frame-rate" : "stutter"; step = TuneLadder.next(avgOk ? fps : stutter, s, what); }
    }
    // far under the goal with only next-launch steps (or nothing) left: Auto never goes below the pack's lowest
    // look, so it points at the preset that does
    boolean farBelow = !worldLagging && (avgFps < target * 0.8 || lowFps < target * 0.4);
    if (step == null) {
      finished = true;
      LOG.info("Everything already at the minimum, nothing left to lower");
      if (farBelow) suggestViking(mc, target);
      return;
    }
    if (step.needsRestart() && farBelow) suggestViking(mc, target);

    raisePhase = false; // we are lowering now: no more raising this session
    pending = s;
    pendingWhat = what.toString();
    pendingRestart = step.needsRestart();
    pendingWhy = worldLagging ? "the world is falling behind"
        : avgOk ? String.format("stutter (1%% low %.0f FPS)", lowFps)
        : (target > TARGET_FPS ? String.format("%.0f FPS, keeping a buffer above %d", avgFps, TARGET_FPS) : String.format("%.0f FPS, aiming for %d+", avgFps, target));
    stillTicks = 0;
    LOG.info("Chose: {} ({}, {} ladder){} - waiting for a menu or standing still", pendingWhat, pendingWhy,
        ladder, pendingRestart ? ", applies next launch" : "");
  }

  // ------------------------------------------------------------------ watching (every tick)

  @SubscribeEvent
  public static void onTick(ClientTickEvent.Post event) {
    if (failed) return;
    try { tick(); } catch (Throwable t) { stop(t); }
  }

  private static void tick() {
    Minecraft mc = Minecraft.getInstance();
    if (!PerformancePresets.isAuto()) { // Auto has finished, or the player picked a preset or Custom
      pending = null;
      // a setting changed by hand is theirs in every mode: noted right away, so a modpack update cannot lose it
      if (mc.level != null && mc.screen == null && ++tick % 20 == 0 && !"Custom".equals(PerformancePresets.mode())) PerformancePresets.lockManualChanges();
      return;
    }
    LocalPlayer p = mc.player;
    if (mc.level == null || p == null) { stillTicks = 0; return; }

    trackStillness(mc, p);

    // while measuring, also watch the built-in server (singleplayer): is the WORLD keeping up?
    if (!finished && pending == null && warmLeft <= 0 && mc.screen == null && !mc.isPaused()) {
      var server = mc.getSingleplayerServer();
      if (server != null) {
        double ms = server.getAverageTickTimeNanos() / 1_000_000.0;
        worldTicks++;
        if (ms > WORLD_LAG_MS) worldLagTicks++;
        worldWorstMs = Math.max(worldWorstMs, ms);
      }
    }

    // Auto only runs for 10 minutes of play in total, then locks in what it found
    if (!mc.isPaused() && ++playTicks % 20 == 0) PerformancePresets.addAutoSecond();
    if (pending == null && PerformancePresets.autoSeconds() >= PerformancePresets.AUTO_LIMIT_SECONDS) {
      PerformancePresets.finishAuto();
      finished = true;
      LOG.info("Auto finished after {} s of play. Final: {}", PerformancePresets.autoSeconds(),
          String.join(" | ", PerformancePresets.loadSettings().summary()));
      toast(mc, "Auto graphics finished", "Your tuned settings stay. Run it again: Pause > ⚙ Presets > Auto");
      return;
    }

    // the player changed a setting themselves? check once a second outside menus, and right before applying
    boolean calmMoment = pending != null && (isCalmScreen(mc) || (mc.screen == null && stillTicks >= STILL_TICKS));
    if ((mc.screen == null && ++tick % 20 == 0) || calmMoment) {
      // shaders are the player's call: follow their toggle quietly, Auto keeps running
      if (PerformancePresets.syncPlayerShaders()) { // re-measure with their choice before changing anything
        LOG.info("Player turned shaders {} - Auto keeps running and won't switch them",
            PerformancePresets.loadSettings().shaders ? "on" : "off");
        pending = null;
        warmLeft = REWARM_NS;
        count = 0;
        sampled = 0;
      }
      calmMoment = calmMoment && pending != null;
      // a setting the player changes by hand is theirs from now on: lock it, keep tuning the rest
      java.util.List<String> nowLocked = PerformancePresets.lockManualChanges();
      if (!nowLocked.isEmpty()) {
        pending = null;
        String names = String.join(", ", nowLocked);
        LOG.info("Player changed {} - locked, Auto keeps tuning the other settings", names);
        toast(mc, "Auto won't touch " + names + " now", "Gold border = yours. Give it back to Auto: Pause > ⚙ Presets");
      }
    }
    if (calmMoment) applyPending(mc);
  }

  private static void applyPending(Minecraft mc) {
    // far-terrain values the player set in that mod's menu since the start are theirs too
    java.util.List<String> yours = PerformancePresets.lockModChanges();
    if (!yours.isEmpty()) LOG.info("Set in another mod's menu, Auto leaves it alone from now on: {}", String.join(", ", yours));
    GfxSettings s = pending;
    pending = null;
    Boolean liveShaders = PerformancePresets.irisShadersOn();
    if (liveShaders != null && !"shaders off".equals(pendingWhat)) s.shaders = liveShaders; // never flip the player's shaders
    java.util.List<String> problems = PerformancePresets.applyTuned(s);
    if (!problems.isEmpty()) LOG.warn("FPS tuner issues: {}", problems);
    steps++;
    LOG.info("Applied step {}: {} ({}) after {} s of Auto", steps, pendingWhat, pendingWhy, PerformancePresets.autoSeconds());
    toast(mc, "Graphics: " + pendingWhat, pendingRestart ? pendingWhy + ", next launch" : pendingWhy);
    boolean wasRaise = pendingRaise;
    pendingRaise = false;
    if (wasRaise && pendingRestart) raisedRestart = true; // a restart-only raise can't be measured: keep checking the live ones
    if ((pendingRestart && !wasRaise) || steps >= MAX_STEPS_PER_SESSION) { finished = true; return; }
    warmLeft = REWARM_NS;
    count = 0;
    sampled = 0;
    worldTicks = 0; worldLagTicks = 0; worldWorstMs = 0;
  }

  private static boolean vikingSuggested;

  /** Auto is at the lowest look the pack allows and the PC is still far under its goal: name the preset below it (once per launch). */
  private static void suggestViking(Minecraft mc, int target) {
    if (vikingSuggested) return;
    vikingSuggested = true;
    LOG.info("Still far below {} FPS on the lowest settings Auto uses - pointing at the Viking preset", target);
    mc.getToasts().addToast(SystemToast.multiline(mc, SystemToast.SystemToastId.LOW_DISK_SPACE,
        Component.literal("Still below " + target + " FPS"),
        Component.literal("Auto is at its lowest settings. The Viking preset goes lower: Pause > Presets")));
  }

  /** Inventory, chests, machines or the pause menu: a hitch here goes unnoticed. Not the options screens. */
  private static boolean isCalmScreen(Minecraft mc) {
    return mc.screen instanceof AbstractContainerScreen<?> || mc.screen instanceof PauseScreen;
  }

  /** Standing still: not moving (also not riding a moving airship), not looking around, not fighting or using items. */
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

  /** Throw away the current sample and wait a little (something big changed, e.g. the shader pack). */
  static void rewarm() {
    warmLeft = Math.max(warmLeft, REWARM_NS);
    count = 0;
    sampled = 0;
  }

  /** Called when the player presses Auto in the Presets menu: start a fresh tuning session. */
  static void restart() {
    ShaderPicker.reset();
    finished = false;
    raisePhase = true;
    raiseSampled = 0;
    raisedRestart = false;
    pendingRaise = false;
    pending = null;
    steps = 0;
    count = 0;
    sampled = 0;
    worldTicks = 0; worldLagTicks = 0; worldWorstMs = 0;
    warmLeft = WARMUP_NS;
  }

  /** Frame limits that drivers, battery savers and monitors commonly hold a game at. */
  static final int[] COMMON_LIMITS = {30, 40, 45, 48, 50, 60, 72, 75, 90, 100};

  /**
   * A limit the game cannot see (a laptop's battery saver, a frame limit set in the graphics driver, AMD Chill) holds
   * the frame rate at a round number with almost no spread. Then lowering settings only makes the game plainer, never
   * faster. Returns that limit, or 0 when the frame rate does not look held by one.
   */
  static int heldByOutsideLimit(double avgFps, double lowFps) {
    if (lowFps < avgFps * 0.9) return 0; // a struggling PC has uneven frames
    for (int c : COMMON_LIMITS) if (avgFps <= c + 0.5 && avgFps >= c - Math.max(1.5, c * 0.025)) return c;
    return 0;
  }

  /** The FPS cap from VSync (monitor refresh) or the frame limit, or 0 when uncapped. */
  static int cap(Minecraft mc) {
    int c = 0;
    try {
      int limit = mc.options.framerateLimit().get();
      if (limit < 260) c = limit;
      if (mc.options.enableVsync().get()) {
        var mon = mc.getWindow().findBestMonitor();
        if (mon != null && mon.getCurrentMode() != null && mon.getCurrentMode().getRefreshRate() > 0)
          c = c == 0 ? mon.getCurrentMode().getRefreshRate() : Math.min(c, mon.getCurrentMode().getRefreshRate());
      }
    } catch (Throwable ignored) {}
    return c;
  }

  /** 90 FPS plus headroom (108), unless VSync or the frame limit caps it lower. */
  static int target(Minecraft mc) {
    int t = (int) Math.round(TARGET_FPS * HEADROOM);
    try {
      int limit = mc.options.framerateLimit().get();
      if (limit < 260) t = Math.min(t, limit);
      if (mc.options.enableVsync().get()) {
        var mon = mc.getWindow().findBestMonitor();
        if (mon != null && mon.getCurrentMode() != null && mon.getCurrentMode().getRefreshRate() > 0)
          t = Math.min(t, mon.getCurrentMode().getRefreshRate());
      }
    } catch (Throwable ignored) {}
    return Math.max(30, t);
  }
}
