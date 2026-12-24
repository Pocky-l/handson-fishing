package com.pockyl.handson_fishing.client.rod;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.handson_fishing.look.RodTints;
import com.pockyl.handson_fishing.rod.RodParts;

import java.util.List;
import java.util.Map;

/**
 * 1.21.11 line: what replaces a rod item's model (ours and the retired rods'): the rod composed of what the stack carries, as it
 * is held or cast ({@link ComposedRod}), and over it the line, the float and the rest code draws ({@link RodExtras}). Put in place
 * of the baked item model itself, so a resource pack that remodels these rods changes nothing here; packs can still change our
 * part models. Without a look for the stack the item's own model draws it.
 */
final class RodItemModel implements ItemModel {
    private final ItemModel plain;

    RodItemModel(ItemModel plain) {
        this.plain = plain;
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack stack, ItemModelResolver resolver, ItemDisplayContext context,
            @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        RodParts parts = RodParts.of(stack);
        LivingEntity holder = owner == null ? null : owner.asLivingEntity();
        ComposedRod rod = parts == null ? null : RodLibrary.current().composed(new RodLibrary.Look(parts.material(), parts.skin(), parts.reel(),
                parts.line(), RodModel.isCast(stack, holder)));
        if (rod == null) {
            plain.update(output, stack, resolver, context, level, owner, seed);
            return;
        }
        // The crank turns, the float swings: the GUI must draw it anew each frame, never keep an old picture.
        output.setAnimated();
        output.appendModelIdentityElement(this);
        RodExtras.holder(holder);
        try {
            boolean bends = rod.bends(context);
            Vector3fc[] extents = extents(rod);
            // One layer per atlas the parts' textures lie on, each drawn with its own atlas bound.
            for (Map.Entry<Identifier, List<BakedQuad>> sheet : rod.drawnByAtlas().entrySet()) {
                ItemStackRenderState.LayerRenderState body = output.newLayer();
                body.setRenderType(PartSheets.cutout(sheet.getKey()));
                // Lit as flat items are in the inventory: the faces turned to the player at full light.
                body.setUsesBlockLight(false);
                if (stack.hasFoil()) {
                    body.setFoilType(ItemStackRenderState.FoilType.STANDARD);
                    output.appendModelIdentityElement(ItemStackRenderState.FoilType.STANDARD);
                }
                body.setTransform(rod.transforms.getTransform(context));
                body.setParticleIcon(rod.particle);
                body.setExtents(() -> extents);
                if (!bends) {
                    // Bent under a catch, the rod is drawn by RodExtras through RodBend instead.
                    body.prepareQuadList().addAll(sheet.getValue());
                }
                int[] tints = body.prepareTintLayers(RodTints.COUNT);
                for (int i = 0; i < RodTints.COUNT; i++) {
                    tints[i] = 0xFF000000 | parts.tint(i);
                }
            }
            ItemStackRenderState.LayerRenderState extras = output.newLayer();
            extras.setTransform(rod.transforms.getTransform(context));
            extras.setupSpecialModel(RodExtras.RENDERER, new RodExtras.Args(stack.copy(), parts, rod, holder, bends));
        } finally {
            RodExtras.holder(null);
        }
    }

    /** The corners of every quad, for the GUI's bounds. */
    private static Vector3fc[] extents(ComposedRod rod) {
        java.util.List<BakedQuad> quads = rod.drawn();
        Vector3fc[] corners = new Vector3fc[quads.size() * 4];
        int i = 0;
        for (BakedQuad quad : quads) {
            for (int v = 0; v < 4; v++) {
                corners[i++] = new Vector3f(quad.position(v));
            }
        }
        return corners;
    }
}
