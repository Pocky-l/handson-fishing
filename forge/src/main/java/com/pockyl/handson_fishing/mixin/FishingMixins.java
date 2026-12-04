package com.pockyl.handson_fishing.mixin;

import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Leaves out the mixins into Aquaculture's classes when Aquaculture is not installed: the mod works without it. */
public final class FishingMixins implements IMixinConfigPlugin {
    private static final Set<String> AQUACULTURE = Set.of(
            "com.pockyl.handson_fishing.mixin.FishFilletRecipeMixin",
            "com.pockyl.handson_fishing.mixin.client.FishMountRendererMixin");

    private boolean aquaculture;

    @Override
    public void onLoad(String mixinPackage) {
        aquaculture = LoadingModList.get().getModFileById("aquaculture") != null;
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return aquaculture || !AQUACULTURE.contains(mixinClassName);
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
