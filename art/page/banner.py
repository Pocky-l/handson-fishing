"""Title banner of the Hands-On Fishing page, a still picture (owner, 2026-12-01: "a picture, not a GIF, so the quality is
good"): one first-person frame of the lake (out of focus and darkened behind the title, the rod and the float sharp on the
right), the name in Fraunces (OFL, fonts/). Drawn at the frame's own width, never scaled up.

Usage (from art/page): python banner.py <frame.png> <out.png> [top 0..1] [shade tint r,g,b]
The tint darkens the scene behind the title: deep lake teal by default, plum 34,14,40 for a pink sunset frame.
The frame is a 1280x720 screenshot without crosshair or HUD in the band used (a resource pack made the crosshair clear).
"""
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

W, H = 1280, 400
K = W / 1600  # the layout was drawn for 1600 wide
TITLE_Y = 52  # the title's top: the text block ends above the float


def scene_masks():
    """Blur and shade behind the title only (the upper left): the float on the water below it stays sharp and bright."""
    x = np.linspace(0, 1, W)[None, :, None]
    y = np.linspace(0, 1, H)[:, None, None]
    below = np.clip((y - 0.6) / 0.16, 0, 1)  # under the subtitle the scene is left as shot
    focus = np.maximum(np.clip((x - 0.45) / 0.3, 0, 1), below)
    shade = np.clip(1.0 - 0.75 * np.clip((0.8 - x) / 0.6, 0, 1) ** 1.1, 0.25, 1.0)
    shade = shade + (1.0 - shade) * below
    return focus, shade


def scene(src, top, masks, tint=(8, 26, 34)):
    src = src.resize((W, round(src.height * W / src.width)), Image.LANCZOS)
    y0 = max(0, min(src.height - H, int(src.height * top)))
    crop = src.crop((0, y0, W, y0 + H))
    sharp = np.array(crop, np.float32)
    soft = np.array(crop.filter(ImageFilter.GaussianBlur(7 * K)), np.float32)
    focus, shade = masks
    bg = soft * (1 - focus) + sharp * focus
    tint = np.array(tint, np.float32)  # a deep colour of the frame, not black
    bg = bg * shade + tint * (1 - shade)
    return Image.fromarray(np.clip(bg, 0, 255).astype(np.uint8), "RGB").convert("RGBA")


def title_layer():
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    font = ImageFont.truetype("fonts/Fraunces.ttf", round(108 * K))
    font.set_variation_by_axes([144, 700, 100, 1])
    small = ImageFont.truetype("fonts/Fraunces.ttf", round(29 * K))
    small.set_variation_by_axes([24, 500, 50, 0])
    tx, ty = round(70 * K), TITLE_Y
    title = "Hands-On Fishing"
    mask = Image.new("L", (W, H), 0)
    ImageDraw.Draw(mask).text((tx, ty), title, font=font, fill=255)
    glow = Image.new("RGBA", (W, H), (90, 200, 210, 0))
    glow.putalpha(mask.filter(ImageFilter.GaussianBlur(22 * K)).point(lambda a: int(a * 0.45)))
    layer.alpha_composite(glow)
    shadow = Image.new("RGBA", (W, H), (0, 14, 20, 0))
    shadow.putalpha(mask.filter(ImageFilter.GaussianBlur(3 * K)).point(lambda a: int(a * 0.85)))
    layer.alpha_composite(shadow, (round(4 * K), round(6 * K)))
    grad = np.zeros((H, W, 4), np.uint8)
    gy = np.clip((np.arange(H)[:, None] - ty - 25 * K) / (140.0 * K), 0, 1)
    top_c, bot_c = np.array([246, 252, 240]), np.array([92, 196, 206])
    grad[..., :3] = (top_c * (1 - gy[..., None]) + bot_c * gy[..., None]).astype(np.uint8)
    grad[..., 3] = np.array(mask)
    layer.alpha_composite(Image.fromarray(grad, "RGBA"))
    d = ImageDraw.Draw(layer)
    text = "Complete on its own, better with other fishing mods"  # no list of mods: it ages with every new one
    line_y = ty + round(160 * K)
    end = tx + font.getbbox(title)[2]  # the rule runs to the title's last letter
    d.line([(tx + 5, line_y), (end, line_y)], fill=(96, 196, 206, 210), width=2)
    d.text((tx + 5, line_y + round(20 * K)), text, font=small, fill=(214, 244, 240, 255))
    return layer


if __name__ == "__main__":
    frame, out = sys.argv[1], sys.argv[2]
    top = float(sys.argv[3]) if len(sys.argv) > 3 else 0.0
    tint = tuple(int(v) for v in sys.argv[4].split(",")) if len(sys.argv) > 4 else (8, 26, 34)
    img = scene(Image.open(frame).convert("RGB"), top, scene_masks(), tint)
    img.alpha_composite(title_layer())
    img.convert("RGB").save(out, optimize=True)
    print(out, img.size)
