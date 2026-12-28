package gg.autosettings.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Applies each border patch only when the mod it draws on is installed (Sodium, Reese's Sodium Options), so a game
 * without them logs no missing-target warning.
 */
public final class MixinPlugin implements IMixinConfigPlugin {
  private boolean sodium, rso;

  @Override
  public void onLoad(String mixinPackage) {
    gg.autosettings.OptionsReset.look();
    sodium = installed("sodium");
    rso = sodium && installed("reeses_sodium_options");
  }

  private static boolean installed(String modId) {
    try {
      return net.neoforged.fml.loading.FMLLoader.getLoadingModList().getModFileById(modId) != null;
    } catch (Throwable t) {
      return false;
    }
  }

  @Override
  public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
    if (mixinClassName.endsWith("SodiumLockBorderMixin")) return sodium;
    if (mixinClassName.endsWith("RsoLockBorderMixin")) return rso;
    return true;
  }

  @Override public String getRefMapperConfig() { return null; }
  @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
  @Override public List<String> getMixins() { return null; }
  @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
  @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
