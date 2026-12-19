package gg.autosettings;

import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * The gold "you set this, Auto leaves it alone" border on Minecraft's own Video Settings screen, for games without
 * Sodium (with Sodium the video settings are Sodium's screen; SodiumLockBorderMixin draws the border there).
 */
@EventBusSubscriber(modid = AutoSettings.MOD_ID, value = Dist.CLIENT)
public final class VanillaLockBorder {
  private static boolean broken;

  private VanillaLockBorder() {}

  @SubscribeEvent
  public static void onRender(ScreenEvent.Render.Post event) {
    if (broken || !(event.getScreen() instanceof VideoSettingsScreen screen)) return;
    try {
      OptionsList list = null;
      for (GuiEventListener child : screen.children()) if (child instanceof OptionsList l) { list = l; break; }
      if (list == null) return;
      Options o = Minecraft.getInstance().options;
      GuiGraphics g = event.getGuiGraphics();
      int top = list.getY(), bottom = list.getBottom();
      for (String key : PerformancePresets.lockedKeys()) {
        OptionInstance<?> opt = switch (key) {
          case "renderDistance" -> o.renderDistance();
          case "simulationDistance" -> o.simulationDistance();
          case "graphics" -> o.graphicsMode();
          case "particles" -> o.particles();
          case "clouds" -> o.cloudStatus();
          case "entityDistance" -> o.entityDistanceScaling();
          case "biomeBlend" -> o.biomeBlendRadius();
          default -> null;
        };
        AbstractWidget w = opt == null ? null : list.findOption(opt);
        if (w == null || !w.visible || w.getY() < top || w.getY() + w.getHeight() > bottom) continue;
        int x0 = w.getX() - 1, y0 = w.getY() - 1, x1 = w.getX() + w.getWidth() + 1, y1 = w.getY() + w.getHeight() + 1;
        g.fill(x0, y0, x1, y0 + 1, LockIndicator.GOLD);
        g.fill(x0, y1 - 1, x1, y1, LockIndicator.GOLD);
        g.fill(x0, y0, x0 + 2, y1, LockIndicator.GOLD); // thicker on the left so it reads at a glance
        g.fill(x1 - 1, y0, x1, y1, LockIndicator.GOLD);
      }
    } catch (Throwable t) {
      broken = true; // never break the settings screen over a border
      FpsTuner.LOG.warn("Lock border on the video settings screen disabled: {}", t.toString());
    }
  }
}
