package gg.autosettings.mixin;

import gg.autosettings.LockIndicator;
import net.caffeinemc.mods.sodium.client.config.structure.Option;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The same gold border on the option rows of Reese's Sodium Options, which replaces Sodium's Video Settings screen
 * with its own. Only applied when Reese's Sodium Options is installed.
 */
@Mixin(targets = "me.flashyreese.mods.reeses_sodium_options.client.gui.frame.option.AbstractOptionRow", remap = false)
public abstract class RsoLockBorderMixin {
  private static boolean asa$off;

  @Shadow public abstract Option getOption();

  @Inject(method = "render", at = @At("TAIL"))
  private void asa$lockBorder(GuiGraphics g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
    if (asa$off) return;
    try {
      LockIndicator.drawRow(getOption(), ((GuiEventListener) (Object) this).getRectangle(), g);
    } catch (Throwable t) { // a version whose rows differ: no border
      asa$off = true;
    }
  }
}
