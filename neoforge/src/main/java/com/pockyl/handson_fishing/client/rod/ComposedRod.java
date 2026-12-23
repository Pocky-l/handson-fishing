package com.pockyl.handson_fishing.client.rod;

import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import org.jetbrains.annotations.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pockyl.handson_fishing.look.RodMaterial;

/**
 * One rod as it is drawn everywhere, the inventory included: its part models put together, placed by {@code item/rod/display}.
 * The float, hook, bait and line are added by code over it ({@link RodExtras}). 1.21.11 line: no baked model of its own; the
 * rod's item model ({@link RodItemModel}) lays its quads into the item's render state.
 */
final class ComposedRod {
    final RodMaterial material;
    /** Whether its line is out: then nothing dangles from the tip. */
    final boolean cast;
    /** The rod without its crank, and the crank: while the crank turns it is drawn apart, at its angle. */
    private final List<BakedQuad> all;
    private final List<BakedQuad> withoutCrankAll;
    /** The same split by the atlas each quad's texture lies on ({@link PartSheets}). */
    private final Map<Identifier, List<BakedQuad>> allByAtlas;
    private final Map<Identifier, List<BakedQuad>> withoutCrankByAtlas;
    @Nullable
    final Part crank;
    final ItemTransforms transforms;
    final TextureAtlasSprite particle;

    ComposedRod(RodMaterial material, boolean cast, QuadSet quads, QuadSet withoutCrank, @Nullable Part crank, ItemTransforms transforms,
            TextureAtlasSprite particle) {
        this.material = material;
        this.cast = cast;
        this.all = List.copyOf(quads.all());
        this.withoutCrankAll = withoutCrank == quads ? all : List.copyOf(withoutCrank.all());
        this.allByAtlas = PartSheets.byAtlas(all);
        this.withoutCrankByAtlas = withoutCrankAll == all ? allByAtlas : PartSheets.byAtlas(withoutCrankAll);
        this.crank = crank;
        this.transforms = transforms;
        this.particle = particle;
    }

    /** Every quad drawn now: the crank's left out while it turns apart. */
    List<BakedQuad> drawn() {
        return crankApart() ? withoutCrankAll : all;
    }

    /** {@link #drawn()} split by atlas: each part of it is drawn with its own atlas bound. */
    Map<Identifier, List<BakedQuad>> drawnByAtlas() {
        return crankApart() ? withoutCrankByAtlas : allByAtlas;
    }

    /** Whether this rod is drawn bent in {@code context}: cast, in someone's hands, a catch on its line. */
    boolean bends(ItemDisplayContext context) {
        boolean held = context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        return cast && held && CastMotion.bend(RodExtras.holder(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true))
                >= RodBend.MIN;
    }

    /** How this rod lies on a page that draws it as a picture. */
    PagePicture onPage() {
        PoseStack icon = new PoseStack();
        transforms.getTransform(ItemDisplayContext.GUI).apply(false, icon.last());
        return PagePicture.of(icon.last().pose());
    }

    /** Whether the crank is drawn apart now: it turns in the hands of the one this rod is drawn for. */
    boolean crankApart() {
        return crank != null && CastMotion.crankTurning(RodExtras.holder());
    }
}
