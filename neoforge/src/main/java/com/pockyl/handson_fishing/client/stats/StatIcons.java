package com.pockyl.handson_fishing.client.stats;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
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

    public static void draw(GuiGraphics graphics, Stat stat, int x, int y) {
        graphics.blit(x, y, 0, SIZE, SIZE, sprite(stat));
    }

    @SuppressWarnings("removal")
    private static TextureAtlasSprite sprite(Stat stat) {
        Minecraft minecraft = Minecraft.getInstance();
        if (stat == Stat.TROPHY) {
            return minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.fromNamespaceAndPath("minecraft", "item/pufferfish"));
        }
        return minecraft.getMobEffectTextures().get(effect(stat));
    }

    private static Holder<MobEffect> effect(Stat stat) {
        return switch (stat) {
            case STRENGTH -> MobEffects.DAMAGE_BOOST;
            case DRAG -> MobEffects.DAMAGE_RESISTANCE;
            case RETRIEVE -> MobEffects.DIG_SPEED;
            case CAST -> MobEffects.MOVEMENT_SPEED;
            case SENSITIVITY -> MobEffects.NIGHT_VISION;
            case STEALTH -> MobEffects.INVISIBILITY;
            case COMFORT -> MobEffects.REGENERATION;
            case BITE -> MobEffects.DOLPHINS_GRACE;
            case LUCK, TROPHY -> MobEffects.LUCK;
        };
    }
}
