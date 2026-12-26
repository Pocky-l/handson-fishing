package com.pockyl.handson_fishing.client.journal;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * The sheet of the journal's drawings, drawn smoothly (linear, with smaller copies) where the game draws textures in crisp pixels. Read
 * in the background as the journal comes up ({@link #prepare}), so that its first page does not halt the game. Render thread only.
 */
final class SmoothSheet extends AbstractTexture {
    /** Smaller copies, for a book seen from afar; more of them would only blur the pencil away. */
    private static final int COPIES = 3;
    private static final String PREFIX = "smooth/";

    private static ResourceLocation known;
    private static CompletableFuture<NativeImage[]> coming;

    /** Read beforehand, for the first load alone. */
    private NativeImage[] ready;

    private SmoothSheet(NativeImage[] ready) {
        this.ready = ready;
    }

    /** Begins to read the sheet; nothing when it was read before. */
    static void prepare() {
        if (known != null || coming != null) {
            return;
        }
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        coming = CompletableFuture.supplyAsync(() -> {
            try {
                return read(resources);
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }, Util.ioPool());
    }

    /** The id the sheet is drawn smoothly by. */
    static ResourceLocation id() {
        if (known == null) {
            NativeImage[] read = null;
            if (coming != null) {
                // A picture that could not be read is read again by the load, which tells of it as of any other texture.
                read = coming.exceptionally(failure -> null).join();
                coming = null;
            }
            ResourceLocation id = Sketch.PICTURE.withPrefix(PREFIX);
            Minecraft.getInstance().getTextureManager().register(id, new SmoothSheet(read));
            known = id;
        }
        return known;
    }

    @Override
    public void load(ResourceManager resources) throws IOException {
        NativeImage[] levels = ready != null ? ready : read(resources);
        ready = null;
        if (RenderSystem.isOnRenderThreadOrInit()) {
            upload(levels);
        } else {
            RenderSystem.recordRenderCall(() -> upload(levels));
        }
    }

    private static NativeImage[] read(ResourceManager resources) throws IOException {
        NativeImage[] levels = new NativeImage[COPIES + 1];
        try (InputStream file = resources.open(Sketch.PICTURE)) {
            levels[0] = NativeImage.read(file);
        }
        for (int level = 1; level <= COPIES; level++) {
            levels[level] = half(levels[level - 1]);
        }
        return levels;
    }

    /** Half as wide and high; clear pixels give no colour of theirs to the mean. */
    private static NativeImage half(NativeImage from) {
        NativeImage to = new NativeImage(Math.max(1, from.getWidth() / 2), Math.max(1, from.getHeight() / 2), false);
        for (int y = 0; y < to.getHeight(); y++) {
            for (int x = 0; x < to.getWidth(); x++) {
                int alpha = 0;
                int red = 0;
                int green = 0;
                int blue = 0;
                for (int n = 0; n < 4; n++) {
                    int pixel = from.getPixelRGBA(Math.min(x * 2 + n % 2, from.getWidth() - 1), Math.min(y * 2 + n / 2, from.getHeight() - 1));
                    int a = pixel >>> 24;
                    alpha += a;
                    blue += (pixel >> 16 & 0xFF) * a;
                    green += (pixel >> 8 & 0xFF) * a;
                    red += (pixel & 0xFF) * a;
                }
                to.setPixelRGBA(x, y, alpha == 0 ? 0 : (alpha + 2) / 4 << 24 | blue / alpha << 16 | green / alpha << 8 | red / alpha);
            }
        }
        return to;
    }

    private void upload(NativeImage[] levels) {
        TextureUtil.prepareImage(getId(), levels.length - 1, levels[0].getWidth(), levels[0].getHeight());
        for (int level = 0; level < levels.length; level++) {
            levels[level].upload(level, 0, 0, 0, 0, levels[level].getWidth(), levels[level].getHeight(), true, true, true, true);
        }
    }

    /** Render types set the filter they were made with, crisp as a rule: this texture keeps its own. */
    @Override
    public void setFilter(boolean blur, boolean mipmap) {
        super.setFilter(true, true);
    }
}
