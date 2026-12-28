package gg.autosettings;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** Auto (per-setting tuning) + Low / Medium / High / Ultra presets. */
public class PresetScreen extends Screen {
  private static final int C_PANEL = 0xE0101016;
  private static final int C_BORDER = 0xFF8C6D3F;
  private static final int C_TEXT = 0xFFE6E0D2;
  private static final int C_DIM = 0xFF9A9486;
  private static final int C_HEAD = 0xFFFFC857;
  private static final int C_GOOD = 0xFF8CE68C;
  private static final int C_INFO = 0xFF66D9EF;

  private final Screen parent;
  private String shownTitle = "";
  private List<String> shownLines = new ArrayList<>();
  private String status = "";
  private int statusColor = C_GOOD;
  private int panelX, panelY, panelW, panelH;
  private PerformancePresets.Detection detection;
  private int lockRowY;
  private int scroll; // first line shown of the text column under the buttons

  public PresetScreen(Screen parent) {
    super(Component.literal("Graphics Presets"));
    this.parent = parent;
  }

  @Override
  protected void init() {
    panelW = Math.min(400, width - 20);
    panelH = Math.min(420, height - 20); // taller when the window allows: the lock row and the notes need the room
    panelX = (width - panelW) / 2;
    panelY = (height - panelH) / 2;
    detection = PerformancePresets.detect();

    if (shownTitle.isEmpty()) {
      String mode = PerformancePresets.mode();
      shownTitle = "Your current settings: " + mode;
      shownLines = PerformancePresets.hasChosen() && !"Custom".equals(mode)
          ? withLiveShaders(PerformancePresets.loadSettings().summary()) : List.of("Your own settings - Auto changes nothing.");
    }

    PerformancePresets.Preset[] ps = PerformancePresets.Preset.values();
    int bw = (panelW - 20 - ps.length * 6) / (ps.length + 1); // Auto plus one button per preset in one row
    addRenderableWidget(Button.builder(Component.literal("✨ Auto"), b -> {
          try {
          detection = PerformancePresets.detect();
          List<String> problems = PerformancePresets.applySmart(detection, true);
          FpsTuner.restart();
          shownTitle = "Auto - tuned setting by setting for this PC";
          shownLines = withLiveShaders(PerformancePresets.loadSettings().summary()); // with what the player set and keeps
          report(problems, "Auto tuning applied. In-game it checks your FPS and lowers one setting at a time if you drop under about "
              + Math.round(FpsTuner.TARGET_FPS * FpsTuner.HEADROOM * 0.95) + " FPS (" + FpsTuner.TARGET_FPS + " with a buffer) or stutter, only while you're in a menu or standing still."
              + " It stops by itself after 10 minutes of play. Change a video setting yourself and Auto leaves that one alone"
              + " (gold border in Video Settings) and keeps tuning the rest."
              + " Shaders are yours: toggle them any time (K). While they are on, Auto starts on the lightest shader pack and moves up only if your PC has room."
              + " Pick a pack yourself in the shader menu and Auto never switches it or turns shaders off, until you unlock it here.");
          rebuildWidgets();
          } catch (Throwable t) { failed(t); }
        })
        .bounds(panelX + 10, panelY + 34, bw, 20)
        .tooltip(Tooltip.create(Component.literal("Read this PC's graphics card, video memory, screen, CPU and RAM and tune each setting to match")))
        .build());
    for (int i = 0; i < ps.length; i++) {
      PerformancePresets.Preset p = ps[i];
      addRenderableWidget(Button.builder(Component.literal(p.label), b -> {
            try {
            List<String> problems = PerformancePresets.applyPreset(p);
            shownTitle = p.label + " - " + p.description;
            shownLines = withLiveShaders(PerformancePresets.loadSettings().summary());
            report(problems, p.label + " applied (automatic FPS check off)."
                + (p == PerformancePresets.Preset.VIKING ? " On integrated graphics a smaller fullscreen resolution (Video Settings) gains the most on top of this." : ""));
            rebuildWidgets();
            } catch (Throwable t) { failed(t); }
          })
          .bounds(panelX + 10 + (i + 1) * (bw + 6), panelY + 34, bw, 20)
          .tooltip(Tooltip.create(Component.literal(p.description)))
          .build());
    }
    addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
        .bounds(panelX + panelW / 2 - 40, panelY + panelH - 26, 80, 20).build());

    // what the player set by hand (video settings, and a shader pack picked in the shader menu): one button each to
    // hand it back to Auto, plus "all"
    java.util.List<String> locks = new java.util.ArrayList<>(PerformancePresets.lockedKeys());
    boolean shaderLock = ShaderPicker.playerPack();
    int entries = locks.size() + (shaderLock ? 1 : 0);
    lockRowY = 0;
    if (entries > 0) {
      int perRow = 4, lw = (panelW - 20 - (perRow - 1) * 4) / perRow;
      int total = entries + 1, rows = (total + perRow - 1) / perRow;
      int top = panelY + panelH - 30 - rows * 22;
      lockRowY = top - 12;
      for (int i = 0; i < total; i++) {
        int col = i % perRow, row = i / perRow;
        int bx = panelX + 10 + col * (lw + 4), by = top + row * 22;
        if (i < locks.size()) {
          String key = locks.get(i), name = PerformancePresets.lockName(key);
          LockButton lb = new LockButton(bx, by, lw, 20, Component.literal(name), b -> {
                handedBack(PerformancePresets.unlock(key), name + " is Auto's again" + (PerformancePresets.isAuto() ? " - it may adjust it while it tunes." : "."));
                rebuildWidgets();
              }, false);
          lb.setTooltip(Tooltip.create(Component.literal("You set " + name.toLowerCase() + " yourself, so Auto leaves it alone. Click to let Auto adjust it again.")));
          addRenderableWidget(lb);
        } else if (i < entries) {
          String pack = PerformancePresets.irisPackName();
          String shown = pack == null || pack.isEmpty() ? "your pack" : ShaderPicker.prettyName(pack);
          LockButton lb = new LockButton(bx, by, lw, 20, Component.literal("Shader pack"), b -> {
                ShaderPicker.unlockPack();
                status = "The shader pack is Auto's again - while shaders are on it settles on the pack this PC can hold.";
                statusColor = C_GOOD; scroll = 0;
                rebuildWidgets();
              }, false);
          lb.setTooltip(Tooltip.create(Component.literal("You picked " + shown + " yourself, so Auto never switches the pack or turns shaders off. Click to let Auto choose the pack again.")));
          addRenderableWidget(lb);
        } else {
          LockButton all = new LockButton(bx, by, lw, 20, Component.literal("Unlock all"), b -> {
                List<String> problems = PerformancePresets.unlockAll();
                if (ShaderPicker.playerPack()) ShaderPicker.unlockPack();
                handedBack(problems, PerformancePresets.lockedKeys().isEmpty() ? "Every setting is Auto's again."
                    : "These settings are Auto's again. What you changed just now stays yours.");
                rebuildWidgets();
              }, true);
          all.setTooltip(Tooltip.create(Component.literal("Let Auto adjust every setting again")));
          addRenderableWidget(all);
        }
      }
    }
  }

  /**
   * Shaders are the player's (K), so the saved list can say "shaders off" while they are on, and the other way round.
   * Show the state the game is really in.
   */
  private static List<String> withLiveShaders(List<String> lines) {
    Boolean live = PerformancePresets.irisShadersOn();
    return live == null ? lines : GfxSettings.withShaders(lines, live, PerformancePresets.irisPackName());
  }

  /** The player gave settings back: they have the value of the current mode again. */
  private void handedBack(List<String> problems, String okText) {
    if (!"Custom".equals(PerformancePresets.mode())) {
      shownTitle = "Your current settings: " + PerformancePresets.mode();
      shownLines = withLiveShaders(PerformancePresets.loadSettings().summary());
    }
    report(problems, okText);
  }

  /** Something went wrong applying: say so here instead of closing the game. */
  private void failed(Throwable t) {
    FpsTuner.LOG.error("Applying graphics settings failed", t);
    status = "Could not apply everything: " + t;
    statusColor = 0xFFFF7A59;
  }

  private void report(List<String> problems, String okText) {
    scroll = 0;
    if (problems.isEmpty()) {
      status = (okText + " " + Support.restartNote()).trim();
      statusColor = C_GOOD;
    } else {
      status = "Applied with issues: " + String.join("; ", problems);
      statusColor = 0xFFFF7A59;
    }
  }

  @Override
  public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    super.renderBackground(g, mouseX, mouseY, partialTick);
    g.fill(panelX, panelY, panelX + panelW, panelY + panelH, C_PANEL);
    g.fill(panelX, panelY, panelX + panelW, panelY + 1, C_BORDER);
    g.fill(panelX, panelY + panelH - 1, panelX + panelW, panelY + panelH, C_BORDER);
    g.fill(panelX, panelY, panelX + 1, panelY + panelH, C_BORDER);
    g.fill(panelX + panelW - 1, panelY, panelX + panelW, panelY + panelH, C_BORDER);
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    super.render(g, mouseX, mouseY, partialTick);
    String mode = PerformancePresets.mode();
    g.drawCenteredString(font, "⚙ Graphics", panelX + panelW / 2, panelY + 8, C_HEAD);
    String extra = "";
    if ("Auto".equals(mode)) {
      long left = Math.max(0, PerformancePresets.AUTO_LIMIT_SECONDS - PerformancePresets.autoSeconds());
      extra = " (" + FpsTuner.TARGET_FPS + "+ FPS with a buffer, " + (left + 59) / 60 + " min of tuning left)";
    }
    g.drawCenteredString(font, "Current: " + mode + extra,
        panelX + panelW / 2, panelY + 20, C_DIM);

    // Everything below the buttons is one column of text that shares the space down to the lock row (or the Done
    // button). On a small GUI it does not all fit (a 2560x1440 screen at automatic GUI scale leaves nine lines above
    // the lock row), so the column scrolls: mouse wheel or Page Up / Page Down. The result of the last click is on top.
    List<Line> col = column();
    int top = panelY + 62, limit = (lockRowY > 0 ? lockRowY : panelY + panelH - 30) - 3;
    scroll = Math.max(0, Math.min(scroll, maxScroll(col, limit - top)));
    int y = top, i = scroll;
    for (; i < col.size(); i++) {
      Line l = col.get(i);
      int pad = i == scroll ? 0 : l.pad();
      if (y + pad + 9 > limit) break;
      y += pad;
      g.drawString(font, l.text(), panelX + 11, y, l.color(), false);
      y += 10;
    }
    if (scroll > 0 || i < col.size()) { // more than fits: a scroll bar at the right edge
      int x = panelX + panelW - 6, h = limit - top, n = Math.max(1, col.size());
      int from = top + h * scroll / n, to = Math.max(from + 8, top + h * i / n);
      g.fill(x, top, x + 2, limit, 0x40FFFFFF);
      g.fill(x, from, x + 2, Math.min(limit, to), C_HEAD);
    }
    if (lockRowY > 0) {
      g.drawString(font, "Yours - Auto leaves these alone (click one to give it back):", panelX + 11, lockRowY, 0xFFFFC857, false);
    }
  }

  /** One wrapped line of the text column: pad is the gap above it when it is not the first line shown. */
  private record Line(FormattedCharSequence text, int color, int pad) {}

  private void block(List<Line> out, String text, int color, int pad) {
    boolean first = true;
    for (FormattedCharSequence s : font.split(FormattedText.of(text), panelW - 22)) {
      out.add(new Line(s, color, first ? pad : 0));
      first = false;
    }
  }

  /** The text under the buttons, most important first. */
  private List<Line> column() {
    List<Line> out = new ArrayList<>();
    // the result of the last click: its first sentence on top, the explanation after the list of settings
    String head = status, rest = "";
    int cut = statusColor == C_GOOD ? status.indexOf(". ") : -1;
    if (cut > 0) { head = status.substring(0, cut + 1); rest = status.substring(cut + 2); }
    if (!head.isEmpty()) block(out, head, statusColor, 0);
    block(out, shownTitle, C_HEAD, out.isEmpty() ? 0 : 4);
    for (int i = 0; i < shownLines.size(); i++) block(out, "• " + shownLines.get(i), C_TEXT, i == 0 ? 2 : 0);
    if (!rest.isEmpty()) block(out, rest, statusColor, 4);
    if (detection != null) {
      PerformancePresets.Detection d = detection;
      if (d.gpuTier() == 0 && !"Viking".equals(PerformancePresets.mode())) {
        block(out, "Tip: this PC draws with integrated graphics. If the game stays choppy, the Viking preset trades looks for frame rate.", 0xFFFFB347, 4);
      }
      String ram = AutoPreset.ramAdvice(d);
      if (ram != null) block(out, "Tip: " + ram, 0xFFFFB347, 4);
      block(out, String.format("This PC: %s%s%s, %dx%d @ %d Hz, %d CPU threads, %.0f GB for Minecraft%s.",
          d.gpu(), d.mobileGpu() ? " (laptop)" : "",
          d.vramGb() > 0 ? String.format(", %.0f GB video memory", d.vramGb()) : "",
          d.width(), d.height(), d.refreshRate(), d.threads(), d.gameRamGb(),
          d.systemRamGb() > 0 ? String.format(" (%.0f GB total)", d.systemRamGb()) : ""), C_INFO, 4);
      if (!d.notes().isEmpty()) block(out, "Adjusted for: " + String.join(", ", d.notes()), C_INFO, 0);
    }
    return out;
  }

  /** The first line the column may start at so that its end is still on the page. */
  private static int maxScroll(List<Line> col, int room) {
    int h = 0;
    for (int s = col.size() - 1; s >= 0; s--) {
      h += 10;                          // line s itself
      if (h - 1 > room) return s + 1;   // starting at s, the end no longer fits
      h += col.get(s).pad();            // its gap counts once a line above it is shown too
    }
    return 0;
  }

  @Override
  public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
    if (scrollY != 0) { scroll += scrollY > 0 ? -2 : 2; return true; }
    return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
  }

  @Override
  public boolean keyPressed(int key, int scanCode, int modifiers) {
    if (key == 267) { scroll += 6; return true; } // Page Down
    if (key == 266) { scroll -= 6; return true; } // Page Up
    return super.keyPressed(key, scanCode, modifiers);
  }

  @Override
  public void onClose() {
    minecraft.setScreen(parent);
  }
}
