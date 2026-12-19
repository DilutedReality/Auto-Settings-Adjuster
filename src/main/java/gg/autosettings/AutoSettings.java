package gg.autosettings;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

/**
 * Auto Settings Adjuster: reads the PC, tunes the video settings (and the costly settings of other installed mods),
 * then checks the frame rate in-game. Presets and per-setting locks in Pause > Presets. Players' games only.
 * Works on its own; every other mod it knows is optional.
 */
@Mod(value = AutoSettings.MOD_ID, dist = Dist.CLIENT)
public class AutoSettings {
  public static final String MOD_ID = "auto_settings_adjuster";

  public AutoSettings() {
    // runs early on every launch, before the other mods read their client settings
    try { PerformancePresets.migrateOldState(); } catch (Throwable ignored) {}
    try { PerformancePresets.enforceRules(); } catch (Throwable ignored) {}
  }
}
