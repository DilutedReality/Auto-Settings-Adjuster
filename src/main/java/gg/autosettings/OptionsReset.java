package gg.autosettings;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.loading.FMLPaths;

/**
 * Did the player's options.txt go missing since the last start (deleted, or replaced by a modpack's own short one)?
 * Then the video settings are Minecraft's defaults, and those must not count as the player's own choice.
 * Looked at from the mixin plugin, before the game reads and rewrites the file. No Minecraft classes here.
 */
public final class OptionsReset {
  private static boolean reset;

  private OptionsReset() {}

  public static void look() {
    try { reset = isReset(FMLPaths.GAMEDIR.get().resolve("options.txt")); }
    catch (Throwable t) { reset = false; }
  }

  /** The game writes every option when it saves: a file without the render distance is not one it saved. */
  static boolean isReset(Path options) throws java.io.IOException {
    if (!Files.exists(options)) return true;
    for (String line : new String(Files.readAllBytes(options), StandardCharsets.UTF_8).split("\n"))
      if (line.startsWith("renderDistance:")) return false;
    return true;
  }

  static boolean happened() { return reset; }
}
