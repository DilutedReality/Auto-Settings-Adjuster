package gg.autosettings;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** A button with a small pixel padlock on the left: closed = a setting you locked, open = give everything back. */
public class LockButton extends Button {
  private static final int GOLD = 0xFFFFC857, DARK = 0xFF3A2A10;
  private final boolean open;

  public LockButton(int x, int y, int w, int h, Component label, OnPress onPress, boolean open) {
    super(x, y, w, h, label, onPress, DEFAULT_NARRATION);
    this.open = open;
  }

  @Override
  public void renderString(GuiGraphics g, Font font, int color) {
    int ix = getX() + 5, iy = getY() + (getHeight() - 9) / 2;
    // shackle (3 rows), open = the left leg lifted off the body
    g.fill(ix + 2, iy, ix + 5, iy + 1, GOLD);
    g.fill(ix + 5, iy + 1, ix + 6, iy + 4, GOLD);
    if (!open) g.fill(ix + 1, iy + 1, ix + 2, iy + 4, GOLD);
    else g.fill(ix + 1, iy + 1, ix + 2, iy + 2, GOLD);
    // body with a keyhole
    g.fill(ix, iy + 4, ix + 7, iy + 9, GOLD);
    g.fill(ix + 3, iy + 5, ix + 4, iy + 7, DARK);
    renderScrollingString(g, font, getMessage(), getX() + 15, getY(), getX() + getWidth() - 3, getY() + getHeight(), color);
  }
}
