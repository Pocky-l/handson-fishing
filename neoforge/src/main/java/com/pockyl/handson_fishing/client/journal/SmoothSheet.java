package com.pockyl.handson_fishing.client.journal;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * The sheet of the journal's drawings, drawn smoothly (linear, with smaller copies) where the game draws textures in crisp pixels. Read
 * in the background as the journal comes up ({@link #prepare}), so that its first page does not halt the game. Render thread only.
 */
final class SmoothSheet implements TextureProvider<SmoothSheet.Levels, TextureResources> {
    /** Smaller copies, for a book seen from afar; more of them would only blur the pencil away. */
    private static final int COPIES = 3;
    private static final String PREFIX = "smooth/";

    private static Identifier known;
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
    static Identifier id() {
        if (known == null) {
            NativeImage[] read = null;
            if (coming != null) {
                // A picture that could not be read is read again by the load, which tells of it as of any other texture.
                read = coming.exceptionally(failure -> null).join();
                coming = null;
            }
            Identifier id = Sketch.PICTURE.withPrefix(PREFIX);
            Minecraft.getInstance().getTextureManager().registerProvider(id, new SmoothSheet(read));
            known = id;
        }
        return known;
    }

    @Override
    public Levels prepareState(ResourceManager resources, Identifier id) throws IOException {
        NativeImage[] levels = ready != null ? ready : read(resources);
        ready = null;
        return new Levels(levels);
    }

    @Override
    public Levels missingState() {
        return new Levels(new NativeImage[] {MissingTextureAtlasSprite.generateMissingImage()});
    }

    @Override
    public TextureResources createTexture(Levels state, Identifier id) {
        NativeImage[] levels = state.images();
        GpuDevice device = RenderSystem.getDevice();
        GpuTexture texture = device.createTexture(() -> "journal drawings", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                GpuFormat.RGBA8_UNORM, levels[0].getWidth(), levels[0].getHeight(), 1, levels.length);
        for (int level = 0; level < levels.length; level++) {
            levels[level].writeToGpuTexture(device.createCommandEncoder(), texture, level, 0, 0, 0);
        }
        return new TextureResources(texture, device.createTextureView(texture),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR, true));
    }

    @Override
    public void dumpContents(Identifier id, Path folder, TextureResources texture) {
        texture.dumpContents(id, folder);
    }

    @Override
    public void releaseTexture(TextureResources texture) {
        texture.close();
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

    /** The sheet and its smaller copies, closed once they are uploaded. */
    record Levels(NativeImage[] images) implements TextureProvider.IntermediaryResources {
        @Override
        public void close() {
            for (NativeImage image : images) {
                image.close();
            }
        }
    }
}
