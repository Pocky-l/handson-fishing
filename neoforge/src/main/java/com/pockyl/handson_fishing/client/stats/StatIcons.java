package com.pockyl.handson_fishing.client.stats;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.inventory.InventoryMenu;

import com.pockyl.handson_fishing.rod.Stat;

/**
 * Each stat's icon: the game's own status effect icons (by id, nothing copied), which already mean what the stats do, and the
 * pufferfish for trophy size. Drawn 9x9 GUI pixels: at GUI scale 2 and up that is the effect icon's own 18 pixels or more.
 */
public final class StatIcons {
    public static final int SIZE = 9;

    private StatIcons() {
    }

    public static void draw(GuiGraphicsExtractor graphics, Stat stat, int x, int y) {
        if (stat == Stat.TROPHY) {
            TextureAtlasSprite pufferfish = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.ITEMS)
                    .getSprite(Identifier.fromNamespaceAndPath("minecraft", "item/pufferfish"));
            graphics.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, pufferfish, x, y, SIZE, SIZE, -1);
            return;
        }
        graphics.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, net.minecraft.client.gui.Hud.getMobEffectSprite(effect(stat)),
                x, y, SIZE, SIZE);
    }

    /** The icon as a sprite of its atlas, for a card drawn in the world. */
    static TextureAtlasSprite sprite(Stat stat) {
        var atlases = Minecraft.getInstance().getAtlasManager();
        return stat == Stat.TROPHY
                ? atlases.getAtlasOrThrow(net.minecraft.data.AtlasIds.ITEMS).getSprite(Identifier.fromNamespaceAndPath("minecraft", "item/pufferfish"))
                : atlases.getAtlasOrThrow(net.minecraft.data.AtlasIds.GUI).getSprite(net.minecraft.client.gui.Hud.getMobEffectSprite(effect(stat)));
    }

    private static Holder<MobEffect> effect(Stat stat) {
        return switch (stat) {
            case STRENGTH -> MobEffects.STRENGTH;
            case DRAG -> MobEffects.RESISTANCE;
            case RETRIEVE -> MobEffects.HASTE;
            case CAST -> MobEffects.SPEED;
            case SENSITIVITY -> MobEffects.NIGHT_VISION;
            case STEALTH -> MobEffects.INVISIBILITY;
            case COMFORT -> MobEffects.REGENERATION;
            case BITE -> MobEffects.DOLPHINS_GRACE;
            case LUCK, TROPHY -> MobEffects.LUCK;
        };
    }
}
