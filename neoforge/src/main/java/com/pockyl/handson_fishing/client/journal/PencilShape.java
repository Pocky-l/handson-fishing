package com.pockyl.handson_fishing.client.journal;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.client.book.PageCanvas;
import com.pockyl.handson_fishing.HandsOnFishing;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A fish not caught yet, as the angler would note it down: its shape from the item's own picture, the corners rounded off, filled with
 * pencil strokes ({@link Sketch#TONE}). An item that is not a flat picture (a model of its own, a special renderer) keeps the library's
 * black shape. Made when first shown, a few a frame, and kept for the pages looked at last. Render thread only.
 */
final class PencilShape {
    /** Shapes kept, more than two spreads of the grid show while one is turned over the other; and made in one frame, so that turning to a page of new fish is not felt. */
    private static final int KEPT = 96;
    private static final int A_FRAME = 2;
    private static final long FRAME_MILLIS = 12L;
    private static final int BLACK = 0xFF000000;
    /** The pencil's colour. */
    private static final int LEAD = 0x4A3828;
    /** The finest picture its shape is taken from, cells a side: finer ones are thinned out to it. */
    private static final int CELLS = 32;
    /** How far the corners are rounded, in sixteenths of the picture. */
    private static final float ROUND = 0.5F;
    /** How far a cell is felt, in spreads of its blur: farther ones add nothing seen, and took seven eighths of the time. */
    private static final float REACH = 5.0F;

    private record Key(Item item, int pixels) {
    }

    /** By last use, the oldest first; an empty value: not a flat picture. */
    private static final Map<Key, Identifier> SHAPES = new LinkedHashMap<>(KEPT, 0.75F, true);
    private static final Identifier NONE = HandsOnFishing.id("journal_shape/none");
    /** The textures of the shapes: the game only draws with them, closing them is ours. */
    private static final Map<Identifier, TextureResources> TEXTURES = new HashMap<>();
    private static Object madeFor;
    private static int[] tone;
    private static long frame;
    private static int made;
    private static int number;

    private PencilShape() {
    }

    /** The shape of {@code stack} in a square of {@code size}. */
    static void draw(PageCanvas canvas, ItemStack stack, float x, float y, float size) {
        // A new language object comes with every reload of the resources: the pictures may be other ones.
        if (madeFor != Language.getInstance()) {
            madeFor = Language.getInstance();
            SHAPES.values().forEach(PencilShape::release);
            SHAPES.clear();
            tone = null;
        }
        int pixels = Math.round(size * Sketch.DENSITY);
        Key key = new Key(stack.getItem(), pixels);
        Identifier shape = SHAPES.get(key);
        if (shape == null) {
            long now = System.currentTimeMillis() / FRAME_MILLIS;
            if (now != frame) {
                frame = now;
                made = 0;
            }
            if (made >= A_FRAME) {
                return;
            }
            made++;
            shape = make(stack, pixels);
            SHAPES.put(key, shape);
            if (SHAPES.size() > KEPT) {
                Iterator<Identifier> oldest = SHAPES.values().iterator();
                release(oldest.next());
                oldest.remove();
            }
        }
        if (shape == NONE) {
            canvas.silhouette(stack, x, y, size, BLACK);
        } else {
            canvas.image(shape, pixels, pixels, 0.0F, 0.0F, pixels, pixels, x, y, size, size, 0xFFFFFFFF, 2);
        }
    }

    private static void release(Identifier shape) {
        if (shape != NONE) {
            Minecraft.getInstance().getTextureManager().release(shape);
            TextureResources texture = TEXTURES.remove(shape);
            if (texture != null) {
                texture.close();
            }
        }
    }

    private static Identifier make(ItemStack stack, int pixels) {
        Minecraft minecraft = Minecraft.getInstance();
        List<BakedQuad> quads = flat(stack);
        if (quads.isEmpty()) {
            return NONE;
        }
        Set<Identifier> seen = new HashSet<>();
        boolean[] cells = new boolean[CELLS * CELLS];
        try {
            if (tone == null) {
                tone = readTone();
            }
            for (BakedQuad quad : quads) {
                if (isWhole(quad) && seen.add(quad.materialInfo().sprite().contents().name())) {
                    mark(cells, quad.materialInfo().sprite());
                }
            }
        } catch (IOException | RuntimeException e) {
            // A picture made in code or by another mod's loader has no file to read: the plain shape does.
            HandsOnFishing.LOGGER.debug("No pencil shape for {}", stack.getItem(), e);
            return NONE;
        }
        if (seen.isEmpty()) {
            return NONE;
        }
        Identifier id = HandsOnFishing.id("journal_shape/" + number++);
        try (NativeImage image = shaded(cells, pixels)) {
            TextureResources texture = TextureResources.from2dImage(() -> "journal shape", image,
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            TEXTURES.put(id, texture);
            minecraft.getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
        }
        return id;
    }

    /**
     * What the item is drawn with in a slot, or nothing when it is no flat picture. The game keeps an item's faces to itself: it is
     * submitted to a collector that only looks at what comes.
     */
    private static List<BakedQuad> flat(ItemStack stack) {
        Minecraft minecraft = Minecraft.getInstance();
        ItemStackRenderState item = new ItemStackRenderState();
        minecraft.getItemModelResolver().updateForTopItem(item, stack, ItemDisplayContext.GUI, minecraft.level, null, 0);
        if (item.isEmpty() || item.usesBlockLight()) {
            return List.of();
        }
        List<BakedQuad> faces = new ArrayList<>();
        boolean[] other = new boolean[1];
        SubmitNodeCollector looks = (SubmitNodeCollector) Proxy.newProxyInstance(PencilShape.class.getClassLoader(),
                new Class<?>[] {SubmitNodeCollector.class}, (self, method, args) -> {
                    if (method.getName().equals("order")) {
                        return self;
                    }
                    boolean isItem = false;
                    for (Object arg : args == null ? new Object[0] : args) {
                        if (method.getName().equals("submitItem") && arg instanceof ItemQuads quads) {
                            isItem = true;
                            faces.addAll(quads.all());
                        }
                    }
                    other[0] |= !isItem;
                    return null;
                });
        item.submit(new PoseStack(), looks, 0, OverlayTexture.NO_OVERLAY, 0);
        return other[0] ? List.of() : faces;
    }

    /** Whether the quad is a flat picture's face: the whole square of the item. */
    private static boolean isWhole(BakedQuad quad) {
        float left = 1.0F;
        float right = 0.0F;
        float low = 1.0F;
        float high = 0.0F;
        for (int i = 0; i < 4; i++) {
            Vector3fc corner = quad.position(i);
            float x = corner.x();
            float y = corner.y();
            left = Math.min(left, x);
            right = Math.max(right, x);
            low = Math.min(low, y);
            high = Math.max(high, y);
        }
        return right - left > 0.99F && high - low > 0.99F;
    }

    private static void mark(boolean[] cells, TextureAtlasSprite sprite) throws IOException {
        Identifier name = sprite.contents().name();
        Identifier file = Identifier.fromNamespaceAndPath(name.getNamespace(), "textures/" + name.getPath() + ".png");
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(file); NativeImage image = NativeImage.read(in)) {
            // Of a moving picture the first frame.
            int wide = Math.min(image.getWidth(), sprite.contents().width());
            int high = Math.min(image.getHeight(), sprite.contents().height());
            for (int y = 0; y < CELLS; y++) {
                for (int x = 0; x < CELLS; x++) {
                    cells[y * CELLS + x] |= image.getPixel((x * 2 + 1) * wide / (CELLS * 2), (y * 2 + 1) * high / (CELLS * 2)) >>> 24 > 127;
                }
            }
        }
    }

    /** How much pencil each pixel of the tone's plate has, 0 to 255. */
    private static int[] readTone() throws IOException {
        Sketch from = Sketch.TONE;
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(Sketch.PICTURE); NativeImage sheet = NativeImage.read(in)) {
            int[] read = new int[from.inkWide * from.inkHigh];
            for (int i = 0; i < read.length; i++) {
                read[i] = sheet.getPixel(from.u + i % from.inkWide, from.v + i / from.inkWide) >>> 24;
            }
            return read;
        }
    }

    private static NativeImage shaded(boolean[] cells, int pixels) {
        // How full it is round a point: the cells blurred along and down, so that half full is the rounded outline.
        float[] along = new float[CELLS * pixels];
        float scale = (float) CELLS / pixels;
        float spread = ROUND * CELLS / 16.0F;
        // For each pixel the weights of the cells within reach, from this one on.
        float[][] kernels = new float[pixels][];
        int[] from = new int[pixels];
        for (int at = 0; at < pixels; at++) {
            float centre = (at + 0.5F) * scale - 0.5F;
            from[at] = Math.max(0, Mth.ceil(centre - REACH * spread));
            float[] kernel = new float[Math.min(CELLS, Mth.floor(centre + REACH * spread) + 1) - from[at]];
            float sum = 0.0F;
            for (int i = 0; i < kernel.length; i++) {
                float off = (from[at] + i - centre) / spread;
                kernel[i] = (float) Math.exp(-0.5F * off * off);
                sum += kernel[i];
            }
            for (int i = 0; i < kernel.length; i++) {
                kernel[i] /= sum;
            }
            kernels[at] = kernel;
        }
        for (int row = 0; row < CELLS; row++) {
            for (int x = 0; x < pixels; x++) {
                float[] kernel = kernels[x];
                float full = 0.0F;
                for (int i = 0; i < kernel.length; i++) {
                    full += cells[row * CELLS + from[x] + i] ? kernel[i] : 0.0F;
                }
                along[row * pixels + x] = full;
            }
        }
        int toneWide = Sketch.TONE.inkWide;
        int toneHigh = Sketch.TONE.inkHigh;
        NativeImage image = new NativeImage(pixels, pixels, true);
        for (int y = 0; y < pixels; y++) {
            float[] kernel = kernels[y];
            for (int x = 0; x < pixels; x++) {
                float full = 0.0F;
                for (int i = 0; i < kernel.length; i++) {
                    full += along[(from[y] + i) * pixels + x] * kernel[i];
                }
                if (full < 0.3F) {
                    continue;
                }
                float grain = tone[y % toneHigh * toneWide + x % toneWide] / 255.0F;
                float inside = step(full, 0.5F, 0.62F) * (0.16F + 0.5F * grain);
                float line = step(full, 0.36F, 0.46F) * (1.0F - step(full, 0.58F, 0.76F)) * (0.6F + 0.4F * grain);
                int alpha = Math.round(255.0F * Math.max(inside, line * 0.92F));
                image.setPixel(x, y, alpha << 24 | LEAD);
            }
        }
        return image;
    }

    private static float step(float value, float from, float to) {
        return Ink.ease((value - from) / (to - from));
    }
}
