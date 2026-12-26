package com.pockyl.handson_fishing.client.journal;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ReloadableTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Util;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * The sheet of the journal's drawings, drawn smoothly (linear, with smaller copies) where the game draws textures in crisp pixels. Read
 * in the background as the journal comes up ({@link #prepare}), so that its first page does not halt the game. Render thread only.
 */
final class SmoothSheet extends ReloadableTexture {
    /** Smaller copies, for a book seen from afar; more of them would only blur the pencil away. */
    private static final int COPIES = 3;
    private static final String PREFIX = "smooth/";

    private static Identifier known;
    private static CompletableFuture<NativeImage[]> coming;

    /** Read beforehand, for the first load alone; then what the last load read, to be uploaded. */
    private NativeImage[] ready;
    private NativeImage[] loaded;

    private SmoothSheet(NativeImage[] ready) {
        super(Sketch.PICTURE);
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
    static Identifier id() {
        if (known == null) {
            NativeImage[] read = null;
            if (coming != null) {
                // A picture that could not be read is read again by the load, which tells of it as of any other texture.
                read = coming.exceptionally(failure -> null).join();
                coming = null;
            }
            Identifier id = Sketch.PICTURE.withPrefix(PREFIX);
            Minecraft.getInstance().getTextureManager().registerAndLoad(id, new SmoothSheet(read));
            known = id;
        }
        return known;
    }

    @Override
    public TextureContents loadContents(ResourceManager resources) throws IOException {
        NativeImage[] levels = ready != null ? ready : read(resources);
        ready = null;
        loaded = levels;
        return new TextureContents(levels[0], null);
    }

    /** {@code image} is the sheet itself, closed by the caller; one that could not be read comes alone. */
    @Override
    protected void doLoad(NativeImage image) {
        NativeImage[] levels = loaded != null && loaded[0] == image ? loaded : new NativeImage[] {image};
        loaded = null;
        GpuDevice device = RenderSystem.getDevice();
        close();
        texture = device.createTexture(() -> "journal drawings", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                TextureFormat.RGBA8, image.getWidth(), image.getHeight(), 1, levels.length);
        textureView = device.createTextureView(texture);
        sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR, true);
        for (int level = 0; level < levels.length; level++) {
            device.createCommandEncoder().writeToTexture(texture, levels[level], level, 0, 0, 0, levels[level].getWidth(),
                    levels[level].getHeight(), 0, 0);
            if (level > 0) {
                levels[level].close();
            }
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
                    int pixel = from.getPixel(Math.min(x * 2 + n % 2, from.getWidth() - 1), Math.min(y * 2 + n / 2, from.getHeight() - 1));
                    int a = pixel >>> 24;
                    alpha += a;
                    red += (pixel >> 16 & 0xFF) * a;
                    green += (pixel >> 8 & 0xFF) * a;
                    blue += (pixel & 0xFF) * a;
                }
                to.setPixel(x, y, alpha == 0 ? 0 : (alpha + 2) / 4 << 24 | red / alpha << 16 | green / alpha << 8 | blue / alpha);
            }
        }
        return to;
    }
}
