package gg.autosettings;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.List;

/**
 * First launch only: read the PC's parts and tune every setting individually, then show a popup.
 * Also warns (every launch) if Minecraft has much less RAM than the PC could give it.
 */
@EventBusSubscriber(modid = AutoSettings.MOD_ID, value = Dist.CLIENT)
public final class AutoPreset {
  private static int ticks;
  private static boolean done;

  @SubscribeEvent
  public static void onClientTick(ClientTickEvent.Post event) {
    if (done) return;
    if (++ticks < 60) return; // let every mod and the window finish starting
    done = true;
    Minecraft mc = Minecraft.getInstance();
    try {
      PerformancePresets.Detection d = PerformancePresets.detect();
      if (!PerformancePresets.hasChosen()) {
        List<String> problems = PerformancePresets.applySmart(d);
        SystemToast.addOrUpdate(mc.getToasts(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
            Component.literal("Graphics tuned for your PC (Auto)"),
            Component.literal("Checks FPS in-game too. Change it: Pause > ⚙ Presets"));
        if (!problems.isEmpty()) FpsTuner.LOG.warn("Auto tune issues: {}", problems);
      } else if (!"Custom".equals(PerformancePresets.mode())) {
        // older versions could tune below the floors (entities and spell particles gone, broken Distant Horizons):
        // lift the saved settings once. Custom is the player's own choice and is left alone.
        PerformancePresets.lockManualChanges(); // anything the player changed after Auto stays theirs
        GfxSettings saved = PerformancePresets.loadSettings(), lifted = saved.copy().applyFloors();
        PerformancePresets.respectLocks(lifted);
        if (!lifted.toMap().equals(saved.toMap())) {
          List<String> problems = PerformancePresets.apply(lifted);
          PerformancePresets.save(PerformancePresets.mode(), lifted);
          FpsTuner.LOG.info("Raised graphics settings that were below Auto's minimum{}", problems.isEmpty() ? "" : ": " + problems);
        }
      }
      String ram = ramAdvice(d);
      if (ram != null) {
        SystemToast.add(mc.getToasts(), SystemToast.SystemToastId.LOW_DISK_SPACE,
            Component.literal(d.gameRamGb() > 16.5 ? "Minecraft has too much memory" : "Minecraft is short on memory"), Component.literal(ram));
      }
    } catch (Throwable t) {
      FpsTuner.LOG.error("Auto tune failed", t);
    }
  }

  /** Advice text if the game has little memory for its number of mods while the PC has plenty to spare, else null. */
  static String ramAdvice(PerformancePresets.Detection d) {
    double game = d.gameRamGb(), sys = d.systemRamGb();
    // far too much: Java's memory clean-up pauses get longer, which shows up as stutter
    if (game > 16.5) return String.format("Minecraft has %.0f GB - too much can cause stutter. Set 10-12 GB in your launcher (CurseForge: Profile Options).", game);
    if (sys <= 0) return null;
    int suggest = HardwareTiers.suggestedRamGb(d.mods(), sys);
    if (suggest == 0 || game >= suggest - 0.6) return null;
    return String.format("Only %.0f GB of your %.0f GB for %d mods. Set %d GB in your launcher (CurseForge: Profile Options).", game, sys, d.mods(), suggest);
  }
}
