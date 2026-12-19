package gg.autosettings.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Applies the Sodium border patch only when Sodium is installed, so a game without Sodium logs no missing-target warning. */
public final class MixinPlugin implements IMixinConfigPlugin {
  private boolean sodium;

  @Override
  public void onLoad(String mixinPackage) {
    try {
      sodium = net.neoforged.fml.loading.FMLLoader.getLoadingModList().getModFileById("sodium") != null;
    } catch (Throwable t) {
      sodium = false;
    }
  }

  @Override
  public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
    return !mixinClassName.endsWith("SodiumLockBorderMixin") || sodium;
  }

  @Override public String getRefMapperConfig() { return null; }
  @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
  @Override public List<String> getMixins() { return null; }
  @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
  @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
