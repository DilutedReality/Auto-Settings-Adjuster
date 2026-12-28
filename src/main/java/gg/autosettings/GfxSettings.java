package gg.autosettings;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Every setting Auto controls (the game's own, shaders, and the levels other mods follow). Plain values, so it can be saved, tuned and compared. */
public final class GfxSettings {
  // vanilla (apply instantly)
  public int renderDistance = 8, simulationDistance = 6, biomeBlend = 1;
  public String graphics = "FANCY";      // FAST / FANCY
  public String particles = "DECREASED"; // MINIMAL / DECREASED / ALL
  public String clouds = "FAST";         // OFF / FAST / FANCY
  public double entityDistance = 0.75;
  // shaders (instant)
  public boolean shaders = false;
  public String shaderPack = "";        // shader pack file name prefix to switch to ("" = keep the current pack)
  // config files (apply after restart)
  public int dhRadius = 64, dhThreads = 2;
  public String dhVertical = "MEDIUM", dhHorizontal = "LOW";
  public int dhTurboThreads = -1;        // Turbo for Distant Horizons: -1 = follows dhThreads, else the player's own number
  // Distant Horizons extras that cost drawing time: 2 = all on (the pack's look), 1 = no ambient shading on far
  // terrain, 0 = also no edge smoothing, opaque far water and a one-pass fade into the real terrain (Viking only)
  public int dhExtras = 2;
  public double weatherParticles = 0.5;
  // Create: Atmospherics (weatherParticles also drives its storm / weather-event / wind-dust particles)
  public int waveQuality = 2;            // 1 nearby, 2 balanced, 3 to the horizon
  public boolean skyExtras = true;       // distant rain curtains (only drawn while shaders are off: with shaders they look like hard grey lines)
  public boolean foliageSway = true;     // leaves and grass move with the wind (vertex work on every plant)
  public boolean soundPhysics = true;
  public int soundRays = 12, soundBounces = 2, soundOcclusionRays = 6;
  public String sodiumDetail = "FANCY";  // FAST / FANCY (leaves + weather)
  // newer client mods
  public int emfLod = 20;                // Entity Model Features: full-detail animation distance (Touch'n Motion / Fresh Animations)
  public String dynLights = "fancy";     // LambDynamicLights: fastest / fast / fancy (held torches, glowing mobs)
  public int glassFx = 2;                // Weatherglass: raindrops, snow and dust on glass (1 light, 2 normal)
  public int waterCircles = 16;          // Visuality: rain ripples on water
  public int wakeParticles = 160;        // Sable Waves: ship wake particles per tick
  public double sprayDensity = 1.0;      // Sable Waves: crest / spray particle density
  // the "extra effects" level other mods follow (Support.Feature.EFFECTS): particle counts, smoke, flames, decals and
  // similar extras of the mods in Support.ALL
  public int fxDetail = 2;               // 0 light, 1 reduced, 2 and 3 full
  // Viking preset: frame rate first. The floors below (applyFloors) are skipped, so the view is shorter and the far
  // terrain and sea plainer than Auto otherwise allows. Saved with the settings, so it survives a restart.
  public boolean bare = false;

  public GfxSettings copy() {
    GfxSettings c = new GfxSettings();
    c.fromMap(toMap());
    return c;
  }

  public Map<String, String> toMap() {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("renderDistance", "" + renderDistance); m.put("simulationDistance", "" + simulationDistance);
    m.put("biomeBlend", "" + biomeBlend); m.put("graphics", graphics); m.put("particles", particles);
    m.put("clouds", clouds); m.put("entityDistance", "" + entityDistance); m.put("shaders", "" + shaders); m.put("shaderPack", shaderPack);
    m.put("dhRadius", "" + dhRadius); m.put("dhThreads", "" + dhThreads); m.put("dhVertical", dhVertical);
    m.put("dhHorizontal", dhHorizontal); m.put("dhTurboThreads", "" + dhTurboThreads); m.put("dhExtras", "" + dhExtras); m.put("weatherParticles", "" + weatherParticles);
    m.put("soundPhysics", "" + soundPhysics); m.put("soundRays", "" + soundRays);
    m.put("soundBounces", "" + soundBounces); m.put("soundOcclusionRays", "" + soundOcclusionRays);
    m.put("sodiumDetail", sodiumDetail); m.put("waveQuality", "" + waveQuality); m.put("skyExtras", "" + skyExtras); m.put("foliageSway", "" + foliageSway);
    m.put("emfLod", "" + emfLod); m.put("dynLights", dynLights); m.put("glassFx", "" + glassFx); m.put("waterCircles", "" + waterCircles);
    m.put("wakeParticles", "" + wakeParticles); m.put("sprayDensity", "" + sprayDensity);
    m.put("fxDetail", "" + fxDetail);
    m.put("bare", "" + bare);
    return m;
  }

  public void fromMap(Map<String, String> m) {
    try {
      if (m.containsKey("renderDistance")) renderDistance = Integer.parseInt(m.get("renderDistance"));
      if (m.containsKey("simulationDistance")) simulationDistance = Integer.parseInt(m.get("simulationDistance"));
      if (m.containsKey("biomeBlend")) biomeBlend = Integer.parseInt(m.get("biomeBlend"));
      if (m.containsKey("graphics")) graphics = m.get("graphics");
      if (m.containsKey("particles")) particles = m.get("particles");
      if (m.containsKey("clouds")) clouds = m.get("clouds");
      if (m.containsKey("entityDistance")) entityDistance = Double.parseDouble(m.get("entityDistance"));
      if (m.containsKey("shaders")) shaders = Boolean.parseBoolean(m.get("shaders"));
      if (m.containsKey("shaderPack")) shaderPack = m.get("shaderPack");
      if (m.containsKey("dhRadius")) dhRadius = Integer.parseInt(m.get("dhRadius"));
      if (m.containsKey("dhThreads")) dhThreads = Integer.parseInt(m.get("dhThreads"));
      if (m.containsKey("dhVertical")) dhVertical = m.get("dhVertical");
      if (m.containsKey("dhHorizontal")) dhHorizontal = m.get("dhHorizontal");
      if (m.containsKey("dhTurboThreads")) dhTurboThreads = Integer.parseInt(m.get("dhTurboThreads"));
      if (m.containsKey("weatherParticles")) weatherParticles = Double.parseDouble(m.get("weatherParticles"));
      if (m.containsKey("dhExtras")) dhExtras = Integer.parseInt(m.get("dhExtras"));
      if (m.containsKey("soundPhysics")) soundPhysics = Boolean.parseBoolean(m.get("soundPhysics"));
      if (m.containsKey("soundRays")) soundRays = Integer.parseInt(m.get("soundRays"));
      if (m.containsKey("soundBounces")) soundBounces = Integer.parseInt(m.get("soundBounces"));
      if (m.containsKey("soundOcclusionRays")) soundOcclusionRays = Integer.parseInt(m.get("soundOcclusionRays"));
      if (m.containsKey("sodiumDetail")) sodiumDetail = m.get("sodiumDetail");
      if (m.containsKey("waveQuality")) waveQuality = Integer.parseInt(m.get("waveQuality"));
      if (m.containsKey("skyExtras")) skyExtras = Boolean.parseBoolean(m.get("skyExtras"));
      if (m.containsKey("foliageSway")) foliageSway = Boolean.parseBoolean(m.get("foliageSway"));
      if (m.containsKey("emfLod")) emfLod = Integer.parseInt(m.get("emfLod"));
      if (m.containsKey("dynLights")) dynLights = m.get("dynLights");
      if (m.containsKey("glassFx")) glassFx = Integer.parseInt(m.get("glassFx"));
      if (m.containsKey("waterCircles")) waterCircles = Integer.parseInt(m.get("waterCircles"));
      if (m.containsKey("wakeParticles")) wakeParticles = Integer.parseInt(m.get("wakeParticles"));
      if (m.containsKey("sprayDensity")) sprayDensity = Double.parseDouble(m.get("sprayDensity"));
      if (m.containsKey("fxDetail")) fxDetail = Integer.parseInt(m.get("fxDetail"));
      if (m.containsKey("bare")) bare = Boolean.parseBoolean(m.get("bare"));
    } catch (NumberFormatException ignored) {}
  }

  /** What these settings mean in this game: the game's own settings, then one line per kind of mod that is installed. */
  public List<String> summary() {
    List<String> l = new ArrayList<>();
    if (bare) l.add("Frame rate first: shorter view and the plainest settings");
    l.add("Render " + renderDistance + " / simulation " + simulationDistance + " chunks, " + graphics.toLowerCase()
        + " graphics, " + particles.toLowerCase() + " particles, clouds " + clouds.toLowerCase());
    String sh = !Mods.iris() ? "" : ", shaders " + (shaders ? "on" + (shaderPack.isEmpty() ? "" : " (" + shaderPack
        .replace("ComplementaryUnbound", "Complementary Unbound").replace("ComplementaryReimagined", "Complementary Reimagined")
        .replace("|", " or ") + ")") : "off");
    l.add("Entity distance " + Math.round(entityDistance * 100) + "%, biome blend " + biomeBlend + sh);
    l.addAll(Support.summary(this));
    return l;
  }

  /** The lines of {@link #summary()} with the shaders as they are in the game right now; pack: its name, or null. */
  static List<String> withShaders(List<String> lines, boolean on, String pack) {
    String now = !on ? "off" : pack == null || pack.isEmpty() ? "on" : "on (" + pack.replace(".zip", "")
        .replace("ComplementaryUnbound", "Complementary Unbound").replace("ComplementaryReimagined", "Complementary Reimagined") + ")";
    List<String> out = new ArrayList<>(lines);
    out.replaceAll(line -> now.equals("on") ? line.replace(", shaders off", ", shaders on")
        : line.replaceFirst(", shaders (on|off).*$", ", shaders " + java.util.regex.Matcher.quoteReplacement(now)));
    return out;
  }

  // ---------------------------------------------------------------- step helpers used by the FPS tuner

  /**
   * Lowest Auto ever goes outside the Viking preset, whatever the PC: below these, entities and spell
   * particles vanish too early, and Distant Horizons draws blocky fake terrain that clashes with the real world. Returns this.
   */
  public GfxSettings applyFloors() {
    if (bare) { // Viking: only what the game itself needs
      if (simulationDistance > renderDistance) simulationDistance = renderDistance;
      return this;
    }
    if ("MINIMAL".equals(particles)) particles = "DECREASED";
    // below these the world itself looks wrong: far terrain clipping into near chunks, hard colour lines at
    // biome edges, a visible line where the sea stops waving
    if (renderDistance < 8) renderDistance = 8;
    if (simulationDistance > renderDistance) simulationDistance = renderDistance;
    if (biomeBlend < 1) biomeBlend = 1;
    if (waveQuality < 2) waveQuality = 2;
    if (entityDistance < 1.0) entityDistance = 1.0;
    if (dhThreads < 2) dhThreads = 2;
    if (dhExtras < 1) dhExtras = 1;
    if ("HEIGHT_MAP".equals(dhVertical) || "LOW".equals(dhVertical)) dhVertical = "MEDIUM";
    if ("LOWEST".equals(dhHorizontal) || "LOW".equals(dhHorizontal)) dhHorizontal = "MEDIUM";
    return this;
  }

  static String down(String value, String... order) {
    for (int i = 1; i < order.length; i++) if (order[i].equals(value)) return order[i - 1];
    return value;
  }
}
