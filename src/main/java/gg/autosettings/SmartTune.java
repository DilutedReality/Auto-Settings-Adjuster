package gg.autosettings;

/**
 * Picks every setting individually from the part of the PC that limits it.
 * Tiers are 0..3 (low..high). gpuTier already includes the laptop penalty; screen resolution is applied
 * per setting (see the 7-argument build), not as a whole-tier drop.
 *
 *   graphics card  -> shaders, graphics, clouds, DH detail, leaves/weather, biome blend, render distance
 *   video memory   -> caps shaders and render distance
 *   CPU threads    -> simulation distance, DH threads, Sound Physics, storm/rain particle counts
 *   game RAM       -> caps render distance, DH view distance and entity distance (all memory-hungry)
 */
public final class SmartTune {
  private SmartTune() {}

  /** Screen size classes for {@link #build(int, int, int, double, double, boolean, int)}. */
  public static final int RES_NORMAL = 0, RES_1440 = 1, RES_4K = 2;

  /** Resolution class from the pixel count: up to ~1200p is normal, 1440p/ultrawide is 1, 4K-class is 2. */
  public static int resLevel(long pixels) {
    return pixels >= 7_500_000L ? RES_4K : pixels >= 3_500_000L ? RES_1440 : RES_NORMAL;
  }

  /** Presets: a fixed recipe, no screen adjustment. */
  public static GfxSettings build(int gpuTier, int cpuTier, int ramTier, double heapGb, double vramGb, boolean mobile) {
    return build(gpuTier, cpuTier, ramTier, heapGb, vramGb, mobile, RES_NORMAL);
  }

  /**
   * Auto: like the preset recipe, then trims only the settings whose cost grows with the number of pixels
   * (clouds, leaves, particles, Distant Horizons detail, and at 4K render distance and shaders).
   * CPU-side settings (simulation distance, entity distance, biome blend, Sound Physics) never change for resolution.
   * Weaker cards get trimmed harder, top cards barely at 1440p.
   */
  public static GfxSettings build(int gpuTier, int cpuTier, int ramTier, double heapGb, double vramGb, boolean mobile, int res) {
    GfxSettings s = base(gpuTier, cpuTier, ramTier, heapGb, vramGb, mobile);
    int g = clamp(gpuTier), c = clamp(cpuTier);
    // Measured on a Ryzen 7 9850X3D + RTX 4080 SUPER (about the best gaming PC there is): the tuner had to turn
    // shaders off for the average, then cut simulation 10 -> 5 and entities 125% -> 100% for the 1% lows.
    // In this pack stutter comes from simulation (Create, airship physics, mobs), not drawing. So Auto starts
    // there instead of spending the first minutes stuttering. Shaders stay the player's choice (K).
    s.shaders = false;
    s.simulationDistance = Math.min(s.renderDistance, new int[]{5, 5, 6, 6}[c]);
    s.entityDistance = Math.min(s.entityDistance, 1.0);
    if (res >= RES_1440) {
      if (g <= 2) s.clouds = GfxSettings.down(s.clouds, "OFF", "FAST", "FANCY");
      if (g <= 1) s.sodiumDetail = "FAST";
    }
    if (res >= RES_4K) {
      s.shaders = false; // 4x the pixels of 1080p: shaders cannot hold 90 FPS there
      s.clouds = GfxSettings.down(s.clouds, "OFF", "FAST", "FANCY");
      if (g <= 2) s.sodiumDetail = "FAST";
      if (g <= 2) s.particles = GfxSettings.down(s.particles, "DECREASED", "ALL");
      s.dhVertical = GfxSettings.down(s.dhVertical, "MEDIUM", "HIGH", "VERY_HIGH");
      if (g <= 2) s.dhRadius = Math.max(32, s.dhRadius / 2);
      // (shaders are already off for Auto; see above)
      s.renderDistance = Math.max(8, s.renderDistance - 2);
      s.simulationDistance = Math.min(s.simulationDistance, s.renderDistance);
    }
    return s.applyFloors();
  }

  private static GfxSettings base(int gpuTier, int cpuTier, int ramTier, double heapGb, double vramGb, boolean mobile) {
    int g = clamp(gpuTier), c = clamp(cpuTier), r = clamp(ramTier);
    GfxSettings s = new GfxSettings();

    // --- graphics card
    s.graphics = g >= 1 ? "FANCY" : "FAST";
    s.clouds = g >= 2 ? "FANCY" : g == 1 ? "FAST" : "OFF";
    s.sodiumDetail = g >= 1 ? "FANCY" : "FAST";
    s.biomeBlend = new int[]{1, 1, 2, 3}[g];
    s.dhVertical = new String[]{"MEDIUM", "MEDIUM", "MEDIUM", "HIGH"}[g];
    s.dhHorizontal = new String[]{"MEDIUM", "MEDIUM", "MEDIUM", "MEDIUM"}[g];
    // shaders only on a top card with room to spare (and never on a laptop chip)
    s.shaders = g >= 3 && !mobile && (vramGb < 0 || vramGb >= 8) && heapGb >= 8;

    // --- render distance: graphics card, capped by memory and VRAM
    int rd = new int[]{8, 8, 12, 14}[g];
    rd = Math.min(rd, new int[]{8, 8, 12, 16}[r]);
    if (vramGb > 0 && vramGb < 3) rd = Math.min(rd, 8);
    else if (vramGb > 0 && vramGb < 6) rd = Math.min(rd, 12);
    s.renderDistance = rd;

    // --- CPU. With integrated graphics the processor and the graphics are one chip sharing power and memory, so
    // background work (far-terrain threads, sound ray tracing) is held down there however many threads it has.
    // Measured: a 12-thread laptop chip with built-in graphics got 4 threads and 28 rays and ran at 43 FPS with a
    // frame over 50 ms every second.
    int bg = g == 0 ? Math.min(c, 1) : c;
    s.simulationDistance = Math.min(rd, new int[]{5, 6, 8, 10}[c]);
    s.dhThreads = new int[]{2, 2, 3, 4}[bg];
    s.dhExtras = g == 0 ? 1 : 2;
    s.soundPhysics = c >= 1;
    s.soundRays = new int[]{8, 12, 20, 28}[bg];
    s.soundBounces = new int[]{2, 2, 3, 4}[bg];
    s.soundOcclusionRays = new int[]{4, 6, 10, 14}[bg];

    // --- particles need both a CPU to simulate them and a GPU to draw them
    int pc = Math.min(g, c);
    s.particles = new String[]{"DECREASED", "DECREASED", "ALL", "ALL"}[pc];
    s.weatherParticles = new double[]{0.25, 0.5, 0.75, 1.0}[pc];
    // Create: Atmospherics sea and sky: drawing cost, so graphics card only
    s.waveQuality = new int[]{2, 2, 2, 3}[g];
    s.skyExtras = g >= 1; // (only shown while shaders are off)
    s.foliageSway = g >= 2;
    s.emfLod = new int[]{12, 16, 20, 32}[pc];
    s.dynLights = new String[]{"fastest", "fast", "fancy", "fancy"}[g];
    s.glassFx = g == 0 ? 1 : 2;
    s.waterCircles = new int[]{8, 12, 16, 16}[g];
    s.wakeParticles = new int[]{60, 100, 160, 160}[pc];
    s.sprayDensity = new double[]{0.5, 0.75, 1.0, 1.0}[pc];
    s.fxDetail = pc;

    // --- Distant Horizons view distance: drawing (GPU) and storing it (RAM)
    int dh = new int[]{32, 64, 128, 192}[g];
    dh = Math.min(dh, new int[]{32, 64, 128, 192}[r]);
    if (g >= 3 && r >= 3 && heapGb >= 12 && (vramGb < 0 || vramGb >= 10)) dh = 256;
    s.dhRadius = dh;

    // --- entity distance: many mobs cost both CPU and RAM
    s.entityDistance = new double[]{1.0, 1.0, 1.0, 1.25}[Math.min(Math.min(g, c), Math.max(r, 1))];
    return s;
  }

  private static int clamp(int t) { return Math.max(0, Math.min(3, t)); }
}
