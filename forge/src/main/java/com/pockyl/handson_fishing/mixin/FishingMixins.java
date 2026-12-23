package com.pockyl.handson_fishing.mixin;

import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Leaves out the mixins into another mod's classes when that mod is not installed: the mod works without it. */
public final class FishingMixins implements IMixinConfigPlugin {
    private static final Set<String> AQUACULTURE = Set.of(
            "com.pockyl.handson_fishing.mixin.FishFilletRecipeMixin",
            "com.pockyl.handson_fishing.mixin.client.FishMountRendererMixin");

    private static final String CUTTING_BOARD = "com.pockyl.handson_fishing.mixin.CuttingBoardRecipeMixin";
    private static final String CAMERA_UNBOUND = "com.pockyl.handson_fishing.mixin.client.CameraUnboundHookMixin";
    private static final String IMMERSIVE_FISHING = "com.pockyl.handson_fishing.mixin.client.ImmersiveFishingHookMixin";
    private static final String ADAPTIVE_MUSIC = "com.pockyl.handson_fishing.mixin.client.AdaptiveMusicHookMixin";

    private static final String PLAYER = "net/minecraft/world/entity/player/Player";
    private static final String LOCAL_PLAYER = "net/minecraft/client/player/LocalPlayer";
    private static final String HOOK = "net/minecraft/world/entity/projectile/FishingHook";
    private static final String STACK = "net/minecraft/world/item/ItemStack";
    private static final String CAMERA_HOOK = "com/pockyl/handson_fishing/compat/CameraHook";

    private boolean aquaculture;
    private boolean farmersDelight;
    private boolean cameraUnbound;
    private boolean immersiveFishing;
    private boolean adaptiveMusic;

    @Override
    public void onLoad(String mixinPackage) {
        aquaculture = LoadingModList.get().getModFileById("aquaculture") != null;
        farmersDelight = LoadingModList.get().getModFileById("farmersdelight") != null;
        cameraUnbound = LoadingModList.get().getModFileById("lumevale_camera") != null;
        immersiveFishing = LoadingModList.get().getModFileById("immersivefishing") != null;
        adaptiveMusic = LoadingModList.get().getModFileById("trueadaptivemusic") != null;
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return (aquaculture || !AQUACULTURE.contains(mixinClassName))
                && (farmersDelight || !CUTTING_BOARD.equals(mixinClassName))
                && (cameraUnbound || !CAMERA_UNBOUND.equals(mixinClassName))
                && (immersiveFishing || !IMMERSIVE_FISHING.equals(mixinClassName))
                && (adaptiveMusic || !ADAPTIVE_MUSIC.equals(mixinClassName));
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
        if (CAMERA_UNBOUND.equals(mixinClassName) || IMMERSIVE_FISHING.equals(mixinClassName) || ADAPTIVE_MUSIC.equals(mixinClassName)) {
            targetClass.methods.forEach(FishingMixins::readStandIn);
        }
        if (CAMERA_UNBOUND.equals(mixinClassName)) {
            targetClass.methods.forEach(FishingMixins::showRod);
        }
    }

    /**
     * Another mod's reads of the player's hook asked of {@code CameraHook} instead. Done here and not with {@code @Redirect}: that
     * one has to know which of their methods are static, and fails the game's start when an update of theirs changes one.
     */
    private static void readStandIn(MethodNode method) {
        for (AbstractInsnNode instruction : method.instructions.toArray()) {
            if (instruction instanceof FieldInsnNode field && field.getOpcode() == Opcodes.GETFIELD && field.desc.equals("L" + HOOK + ";")
                    && (field.owner.equals(PLAYER) || field.owner.equals(LOCAL_PLAYER))) {
                method.instructions.set(field, new MethodInsnNode(Opcodes.INVOKESTATIC, CAMERA_HOOK, "of", "(L" + PLAYER + ";)L" + HOOK + ";", false));
            }
        }
    }

    /**
     * Camera Unbound knows only vanilla's fishing rod (by its id in {@code kind}, by the item itself in {@code itemKind}): the item
     * it sorts there goes through {@code CameraHook} first.
     */
    private static void showRod(MethodNode method) {
        if (!(method.name.equals("kind") || method.name.equals("itemKind")) || !method.desc.startsWith("(L" + STACK + ";)")) {
            return;
        }
        int argument = (method.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        InsnList head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ALOAD, argument));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CAMERA_HOOK, "shown", "(L" + STACK + ";)L" + STACK + ";", false));
        head.add(new VarInsnNode(Opcodes.ASTORE, argument));
        method.instructions.insert(head);
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
