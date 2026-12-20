package gg.autosettings.mixin;

import gg.autosettings.LockIndicator;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gold border round every option in Sodium's Video Settings that the player locked (Auto leaves it alone). Only applied when Sodium is installed. */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gui.options.control.ControlElement", remap = false)
public abstract class SodiumLockBorderMixin {
  private static boolean asa$off;

  @Inject(method = "render", at = @At("TAIL"))
  private void asa$lockBorder(GuiGraphics g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
    if (asa$off) return;
    try {
      LockIndicator.draw(this, g);
    } catch (Throwable t) { // a Sodium version whose screen classes differ (LockIndicator could not even load): no border
      asa$off = true;
    }
  }
}
