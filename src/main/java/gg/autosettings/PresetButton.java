package gg.autosettings;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** "⚙ Presets" in the top left corner of the pause menu (next to the Gears & Grimoires Guide button when that mod is installed). */
@EventBusSubscriber(modid = AutoSettings.MOD_ID, value = Dist.CLIENT)
public final class PresetButton {
  private PresetButton() {}

  @SubscribeEvent
  public static void onScreenInit(ScreenEvent.Init.Post event) {
    if (event.getScreen() instanceof PauseScreen pause && pause.showsPauseMenu()) {
      int x = Mods.has("gg_guide") ? 74 : 4;
      event.addListener(Button.builder(Component.literal("⚙ Presets"), b -> Minecraft.getInstance().setScreen(new PresetScreen(pause)))
          .bounds(x, 6, 70, 20)
          .tooltip(Tooltip.create(Component.literal("Graphics: Auto, Viking / Low / Medium / High / Ultra, and settings you locked")))
          .build());
    }
  }
}
