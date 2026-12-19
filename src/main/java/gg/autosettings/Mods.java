package gg.autosettings;

import java.util.function.Predicate;

/**
 * Which other mods are installed. Nothing in Auto needs any of them: every setting of another mod is only tuned,
 * listed and stepped when that mod is loaded, and the game's own settings work with no other mod at all.
 *
 * Offline tests replace the check (see {@link #override}) so the whole settings path can run without Minecraft.
 */
public final class Mods {
  private Mods() {}

  /** Test hook: when set, answers "is this mod installed" instead of the game's mod list. */
  public static Predicate<String> override;
  /** Test hook: the number of installed mods, when the game's mod list is not there. */
  public static int overrideCount = 300;

  public static boolean has(String id) {
    if (override != null) return override.test(id);
    try {
      net.neoforged.fml.ModList list = net.neoforged.fml.ModList.get();
      return list != null && list.isLoaded(id);
    } catch (Throwable t) {
      return false;
    }
  }

  public static boolean any(String... ids) {
    for (String id : ids) if (has(id)) return true;
    return false;
  }

  /** How many mods are loaded: a rough measure of how much memory the game needs. */
  public static int count() {
    if (override != null) return overrideCount;
    try {
      net.neoforged.fml.ModList list = net.neoforged.fml.ModList.get();
      return list == null ? 0 : list.size();
    } catch (Throwable t) {
      return 0;
    }
  }

  /** The renderer: Sodium or Embeddium (the two cannot be installed together). */
  public static boolean sodium() { return has("sodium"); }
  public static boolean embeddium() { return has("embeddium") && !has("sodium"); }
  public static boolean iris() { return has("iris") || has("oculus"); }
  public static boolean distantHorizons() { return has("distanthorizons"); }
  public static boolean soundPhysics() { return has("sound_physics_remastered"); }
  public static boolean atmospherics() { return has("aeronauticswinds"); }
}
