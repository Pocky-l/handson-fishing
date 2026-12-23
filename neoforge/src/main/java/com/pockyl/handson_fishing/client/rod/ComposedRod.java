package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.look.RodMaterial;

import java.util.List;

/**
 * One rod as it is drawn everywhere, the inventory included: its part models put together, placed by {@code item/rod/display}.
 * The float, hook, bait and line are added by code over it ({@link RodExtras}).
 */
final class ComposedRod implements BakedModel {
    final RodMaterial material;
    /** Whether its line is out: then nothing dangles from the tip. */
    final boolean cast;
    private final QuadSet quads;
    /** The rod without its crank, and the crank: while the crank turns it is drawn apart, at its angle. */
    private final QuadSet withoutCrank;
    private final List<BakedQuad> all;
    private final List<BakedQuad> withoutCrankAll;
    @Nullable
    final BakedModel crank;
    private final ItemTransforms transforms;
    private final TextureAtlasSprite particle;

    ComposedRod(RodMaterial material, boolean cast, QuadSet quads, QuadSet withoutCrank, @Nullable BakedModel crank,
            ItemTransforms transforms, TextureAtlasSprite particle) {
        this.material = material;
        this.cast = cast;
        this.quads = quads;
        this.withoutCrank = withoutCrank;
        this.all = quads.all();
        this.withoutCrankAll = withoutCrank == quads ? all : withoutCrank.all();
        this.crank = crank;
        this.transforms = transforms;
        this.particle = particle;
    }

    /** The view the item renderer is drawing a rod for now: it places the model before it asks for the quads. */
    @Nullable
    private static ItemDisplayContext drawing;

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
        if (drawing != null && bends(drawing)) {
            // Bent under a catch: drawn by RodExtras through RodBend instead.
            return List.of();
        }
        return (crankApart() ? withoutCrank : quads).get(side);
    }

    /** Every quad drawn now, whatever its side: the crank's left out while it turns apart. */
    List<BakedQuad> drawn() {
        return crankApart() ? withoutCrankAll : all;
    }

    /** Whether this rod is drawn bent in {@code context}: cast, in someone's hands, a catch on its line. */
    boolean bends(ItemDisplayContext context) {
        boolean held = context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        return cast && held && CastMotion.bend(RodExtras.holder(), Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true)) >= RodBend.MIN;
    }

    /** How this rod lies on a page that draws it as a picture. */
    PagePicture onPage() {
        PoseStack icon = new PoseStack();
        transforms.getTransform(ItemDisplayContext.GUI).apply(false, icon);
        return PagePicture.of(icon.last().pose());
    }

    /** Whether the crank is drawn apart now: it turns in the hands of the one this rod is drawn for. */
    boolean crankApart() {
        return crank != null && CastMotion.crankTurning(RodExtras.holder());
    }

    @Override
    public BakedModel applyTransform(ItemDisplayContext context, PoseStack poseStack, boolean leftHand) {
        transforms.getTransform(context).apply(leftHand, poseStack);
        drawing = context;
        return this;
    }

    @Override
    public boolean useAmbientOcclusion() {
        return true;
    }

    @Override
    public boolean isGui3d() {
        return true;
    }

    /**
     * Lit as flat items are in the inventory: the faces turned to the player at full light, so the 3D rod in a slot is as bright
     * as the sprites beside it (block light would leave its sides at 40-65 %).
     */
    @Override
    public boolean usesBlockLight() {
        return false;
    }

    @Override
    public boolean isCustomRenderer() {
        return false;
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return particle;
    }

    @Override
    public ItemTransforms getTransforms() {
        return transforms;
    }

    @Override
    public ItemOverrides getOverrides() {
        return ItemOverrides.EMPTY;
    }
}
