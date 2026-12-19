package gg.autosettings;

import net.caffeinemc.mods.sodium.client.config.structure.Option;
import net.caffeinemc.mods.sodium.client.gui.options.control.ControlElement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** Draws the "you set this, Auto leaves it alone" border on Sodium's option rows. */
public final class LockIndicator {
  public static final int GOLD = 0xFFFFC857;
  private static boolean broken;

  private LockIndicator() {}

  /** Our settings key for a Sodium option row, or null if Auto doesn't control it. */
  static String keyOf(Option option) {
    Component name = option.getName();
    if (name != null && name.getContents() instanceof TranslatableContents tc) return PerformancePresets.LOCK_KEYS.get(tc.getKey());
    return null;
  }

  public static void draw(Object element, GuiGraphics g) {
    if (broken) return;
    try {
      ControlElement e = (ControlElement) element;
      String key = keyOf(e.getOption());
      if (key == null || !PerformancePresets.isLocked(key)) return;
      ScreenRectangle r = e.getRectangle();
      int x0 = r.left(), y0 = r.top(), x1 = r.right(), y1 = r.bottom();
      g.fill(x0, y0, x1, y0 + 1, GOLD);
      g.fill(x0, y1 - 1, x1, y1, GOLD);
      g.fill(x0, y0, x0 + 2, y1, GOLD); // thicker on the left so it reads at a glance
      g.fill(x1 - 1, y0, x1, y1, GOLD);
    } catch (Throwable t) {
      broken = true; // a Sodium update changed its screen: never break the menu over a border
      FpsTuner.LOG.warn("Lock border disabled: {}", t.toString());
    }
  }
}
