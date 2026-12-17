# -*- coding: utf-8 -*-
"""Generates the Azhal phone skin (frame + mask) and the Azhal wallpapers.

Usage:  python tools/gen_assets.py [path-to-azhal-logos-folder]
The logos folder is optional; when it is missing the files already in
brand/ are used.
"""
import glob
import math
import os
import shutil
import sys

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageMath

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BRAND = os.path.join(ROOT, "brand")
SKIN = os.path.join(ROOT, "skin", "azhal_phone")
WALL = os.path.join(ROOT, "wallpaper")

# Azhal identity
INK = (11, 11, 13)
SURFACE = (22, 22, 26)
SAND = (245, 241, 232)
ORANGE = (255, 122, 26)
TEAL = (31, 200, 169)

# Display: 402 x 874 pt at 2x, the same logical size as a 6.3" Pro phone.
DW, DH = 804, 1748
# Corners are superellipses (squircles): |x/a|^n + |y/a|^n = 1.
# CORNER is the length "a" of the curve along each edge of the glass.
# The emulator always paints the display as a full rectangle, so its square
# corner has to stay inside the phone body:  0.182 * CORNER < BEZEL + RIM  (n = 5).
CORNER = 126
EXPONENT = 5.0
BEZEL = 10              # black border around the glass, equal on all four sides
RIM = 14                # titanium band
BTN = 4                 # how far the side buttons stick out
MARGIN = BEZEL + RIM
FW, FH = DW + 2 * (MARGIN + BTN), DH + 2 * MARGIN
OX, OY = MARGIN + BTN, MARGIN   # display origin inside the frame

# Capsule cutout at the top of the glass,
# vertically centred on the status-bar clock (the system puts it at y = 77).
ISL_W, ISL_H, ISL_Y = 236, 68, 43

SS = 4  # supersampling


def copy_brand(src):
    os.makedirs(BRAND, exist_ok=True)
    wanted = {
        "03-": "logo-vertical-dark.png",
        "01-": "logo-horizontal-dark.png",
        "05-": "mark-dark.png",
        "13-": "app-icon-1024.png",
    }
    if not src or not os.path.isdir(src):
        return
    for prefix, name in wanted.items():
        hits = glob.glob(os.path.join(src, prefix + "*.png"))
        if hits:
            shutil.copyfile(hits[0], os.path.join(BRAND, name))


def outline(offset, steps=48):
    """Glass outline grown outwards by `offset` px, as a polygon in frame pixels.

    Each point of the squircle is pushed along its normal, so every ring drawn
    with this is exactly `offset` away from the glass all the way round: the
    bezel and the band keep one thickness through the corners.
    """
    a, n = CORNER, EXPONENT
    arc = []
    for i in range(steps + 1):
        t = (math.pi / 2) * i / steps
        c, s = math.cos(t), math.sin(t)
        x, y = a * c ** (2 / n), a * s ** (2 / n)          # from the corner centre
        gx, gy = (x / a) ** (n - 1), (y / a) ** (n - 1)    # normal direction
        g = math.hypot(gx, gy)
        arc.append((x + offset * gx / g, y + offset * gy / g))
    pts = []
    # corner centres and the sign of (x, y) in each quadrant, clockwise from top-right
    for cx, cy, sx, sy, rev in (
        (DW - a, a, 1, -1, True),
        (DW - a, DH - a, 1, 1, False),
        (a, DH - a, -1, 1, True),
        (a, a, -1, -1, False),
    ):
        seq = reversed(arc) if rev else arc
        pts.extend((OX + cx + sx * x, OY + cy + sy * y) for x, y in seq)
    return pts


def fill_outline(draw, offset, fill):
    draw.polygon([(x * SS, y * SS) for x, y in outline(offset)], fill=fill)


def make_skin():
    os.makedirs(SKIN, exist_ok=True)
    size = (FW * SS, FH * SS)

    # ---- frame -----------------------------------------------------------
    big = Image.new("RGBA", size, (0, 0, 0, 0))
    d = ImageDraw.Draw(big)

    # slim side buttons, the same metal as the band (drawn first, body covers them)
    def button(x0, y0, x1, y1):
        d.rounded_rectangle([x0 * SS, y0 * SS, x1 * SS, y1 * SS], radius=2 * SS, fill=(132, 128, 122, 255))
        d.rounded_rectangle([x0 * SS, (y0 + 2) * SS, x1 * SS, (y1 - 2) * SS], radius=2 * SS,
                            fill=(190, 185, 177, 255))

    button(0, 318, BTN + 6, 366)              # action
    button(0, 420, BTN + 6, 522)              # volume up
    button(0, 546, BTN + 6, 648)              # volume down
    button(FW - BTN - 6, 486, FW, 650)        # power

    # titanium band shaded like a rounded edge (dark outline, soft falloff, a
    # light sheen, inner shadow), then the black border around the glass
    bands = [
        (MARGIN, (92, 89, 84)),
        (MARGIN - 1.2, (150, 146, 139)),
        (MARGIN - 2.6, (192, 187, 179)),
        (MARGIN - 6.0, (216, 211, 203)),
        (MARGIN - 9.0, (186, 181, 173)),
        (MARGIN - 12.0, (128, 124, 118)),
        (BEZEL + 0.9, (30, 29, 28)),
        (BEZEL, (3, 3, 4)),
    ]
    for offset, color in bands:
        fill_outline(d, offset, color + (255,))

    frame = big.resize((FW, FH), Image.LANCZOS)
    frame.save(os.path.join(SKIN, "back.png"))

    # ---- mask (drawn over the display) ----------------------------------
    # Opaque everywhere outside the glass squircle and inside the capsule.
    glass = Image.new("L", size, 255)
    gdraw = ImageDraw.Draw(glass)
    fill_outline(gdraw, 0, 0)
    ix = (DW - ISL_W) // 2
    gdraw.rounded_rectangle(
        [(OX + ix) * SS, (OY + ISL_Y) * SS, (OX + ix + ISL_W) * SS, (OY + ISL_Y + ISL_H) * SS],
        radius=(ISL_H // 2) * SS, fill=255)
    box = (OX, OY, OX + DW, OY + DH)
    m = glass.resize((FW, FH), Image.LANCZOS).crop(box)
    # The emulator paints the display as a rectangle. Cover its corners with the
    # frame's own pixels (black border + band) so the glass ends on the curve.
    mask = frame.crop(box).convert("RGB").convert("RGBA")
    mask.paste((0, 0, 0, 255), (ix - 4, ISL_Y - 4, ix + ISL_W + 4, ISL_Y + ISL_H + 4))
    mask.putalpha(m)
    # camera lens glint inside the capsule
    gd = ImageDraw.Draw(mask)
    cx, cy = ix + ISL_W - 44, ISL_Y + ISL_H // 2
    gd.ellipse([cx - 11, cy - 11, cx + 11, cy + 11], fill=(14, 16, 26, 255))
    gd.ellipse([cx - 4, cy - 5, cx + 1, cy], fill=(40, 46, 78, 255))
    mask.save(os.path.join(SKIN, "mask.png"))

    # The same corner for Android itself. SystemUI paints its own screen corners
    # (a 233 px circle on this image, which shows as black wedges); the scripts
    # hand it this path instead so the system clips to the frame's squircle.
    a, n, steps = CORNER, EXPONENT, 40
    cmds = ["M0,0", "L%d,0" % a]
    for i in range(steps + 1):
        t = (math.pi / 2) * (1 - i / steps)
        cmds.append("L%.1f,%.1f" % (a - a * math.cos(t) ** (2 / n), a - a * math.sin(t) ** (2 / n)))
    with open(os.path.join(SKIN, "system-corner.txt"), "w", newline="\n") as f:
        f.write("%d\n%s Z\n" % (a, " ".join(cmds)))

    layout = f"""parts {{
  device {{
    display {{
      width {DW}
      height {DH}
      x 0
      y 0
    }}
  }}
  portrait {{
    background {{
      image back.png
    }}
    foreground {{
      mask mask.png
    }}
  }}
}}
layouts {{
  portrait {{
    width {FW}
    height {FH}
    event EV_SW:0:1
    part1 {{
      name portrait
      x 0
      y 0
    }}
    part2 {{
      name device
      x {OX}
      y {OY}
    }}
  }}
}}
"""
    with open(os.path.join(SKIN, "layout"), "w", newline="\n") as f:
        f.write(layout)


def glow(size, center, radius, color, strength):
    """Soft radial light, rendered small and scaled up."""
    w, h = size
    s = 8
    small = Image.new("L", (w // s, h // s), 0)
    cx, cy = center[0] // s, center[1] // s
    r = radius // s
    ImageDraw.Draw(small).ellipse([cx - r, cy - r, cx + r, cy + r], fill=int(255 * strength))
    small = small.filter(ImageFilter.GaussianBlur(r * 0.55))
    a = small.resize(size, Image.BICUBIC)
    layer = Image.new("RGB", size, color)
    return layer, a


def tint(img, color, opacity):
    """Recolour an RGBA image to a flat colour, keeping its alpha."""
    a = img.getchannel("A").point(lambda v: int(v * opacity))
    out = Image.new("RGBA", img.size, color + (0,))
    out.putalpha(a)
    return out


def base_canvas(w, h):
    img = Image.new("RGB", (w, h), INK)
    for center, radius, color, strength in [
        ((int(w * 0.92), int(h * 0.10)), int(w * 0.85), ORANGE, 0.42),
        ((int(w * 0.02), int(h * 0.86)), int(w * 0.80), TEAL, 0.30),
        ((int(w * 0.55), int(h * 0.50)), int(w * 0.70), SURFACE, 0.9),
    ]:
        layer, a = glow((w, h), center, radius, color, strength)
        img.paste(layer, (0, 0), a)
    # fine grain so the gradients do not band
    noise = Image.effect_noise((w, h), 9).convert("L")
    grain = Image.merge("RGB", (noise, noise, noise))
    img = ImageChops.overlay(img, Image.blend(Image.new("RGB", (w, h), (128, 128, 128)), grain, 0.10))
    return img


def make_wallpapers():
    os.makedirs(WALL, exist_ok=True)
    w, h = DW * 2, DH * 2   # 1608 x 3496, crisp at any scale

    mark = Image.open(os.path.join(BRAND, "mark-dark.png")).convert("RGBA")
    logo = Image.open(os.path.join(BRAND, "logo-vertical-dark.png")).convert("RGBA")

    # Home: black glass look. Pure black with a very soft grey glow in the middle,
    # so the glass surfaces and icon rims have something to catch.
    # The glow is computed in floating point and dithered before it is rounded,
    # otherwise such a faint gradient shows as rings.
    peak, diameter = 42.0, int(w * 1.75)   # brightest point is #2A2A2A
    falloff = Image.radial_gradient("L").point(lambda v: int(((255 - v) / 255.0) ** 2.3 * 255))
    spot = falloff.convert("F").resize((diameter, diameter), Image.BICUBIC).point(lambda v: v * peak / 255.0)
    light = Image.new("F", (w, h), 0.0)
    light.paste(spot, ((w - diameter) // 2, int(h * 0.54) - diameter // 2))
    dither = Image.effect_noise((w, h), 1.1).convert("F").point(lambda v: v - 128.0)
    summed = ImageMath.lambda_eval(lambda _: _["a"] + _["b"] + 0.5, a=light, b=dither)
    grey = summed.convert("L")
    home = Image.merge("RGB", (grey, grey, grey))
    # the Azhal mark, ghosted so the icons stay readable
    mw = int(w * 1.0)
    big = mark.resize((mw, int(mark.height * mw / mark.width)), Image.LANCZOS)
    ghost = tint(big, SAND, 0.05)
    home.paste(ghost, (int(w * 0.19), int(h * 0.46)), ghost)
    home.save(os.path.join(WALL, "azhal-home.png"), optimize=True)

    # Lock: the full logo, centred below the clock.
    lock = base_canvas(w, h)
    lw = int(w * 0.46)
    lg = logo.resize((lw, int(logo.height * lw / logo.width)), Image.LANCZOS)
    lock.paste(lg, ((w - lw) // 2, int(h * 0.47)), lg)
    lock.save(os.path.join(WALL, "azhal-lock.png"), optimize=True)


def make_bootanimation():
    """boot/bootanimation.zip: the Azhal logo fades in on the Azhal background, then breathes.

    Android's format: desc.txt plus numbered frames, in a zip stored without compression.
    """
    import io
    import math
    import zipfile

    out_dir = os.path.join(ROOT, "boot")
    os.makedirs(out_dir, exist_ok=True)
    w, h = DW, DH
    base = base_canvas(w, h)
    logo = Image.open(os.path.join(BRAND, "logo-vertical-dark.png")).convert("RGBA")
    lw = int(w * 0.50)
    logo = logo.resize((lw, int(logo.height * lw / logo.width)), Image.LANCZOS)
    pos = ((w - lw) // 2, (h - logo.height) // 2)
    with_logo = base.copy()
    with_logo.paste(logo, pos, logo)
    halo_layer, halo_a = glow((w, h), (w // 2, h // 2), int(w * 0.55), ORANGE, 0.30)

    def jpeg(img):
        buf = io.BytesIO()
        img.save(buf, "JPEG", quality=88)
        return buf.getvalue()

    intro, loop = 20, 30
    with zipfile.ZipFile(os.path.join(out_dir, "bootanimation.zip"), "w", zipfile.ZIP_STORED) as z:
        z.writestr("desc.txt", "%d %d 30\np 1 0 part0\np 0 0 part1\n" % (w, h))
        for i in range(intro):
            t = (i + 1) / intro
            t = t * t * (3 - 2 * t)
            z.writestr("part0/%05d.jpg" % i, jpeg(Image.blend(base, with_logo, t)))
        for i in range(loop):
            k = 0.5 - 0.5 * math.cos(2 * math.pi * i / loop)
            frame = base.copy()
            frame.paste(halo_layer, (0, 0), halo_a.point(lambda v: int(v * k)))
            frame.paste(logo, pos, logo)
            z.writestr("part1/%05d.jpg" % i, jpeg(frame))
    with_logo.save(os.path.join(out_dir, "preview.png"))


def make_app_assets():
    """Icons, splash logo and bundled wallpapers for the two Android apps."""
    apps = os.path.join(ROOT, "apps")
    icon = Image.open(os.path.join(BRAND, "app-icon-1024.png")).convert("RGBA")
    mark = Image.open(os.path.join(BRAND, "mark-dark.png")).convert("RGBA")
    logo = Image.open(os.path.join(BRAND, "logo-vertical-dark.png")).convert("RGBA")
    bg = icon.getpixel((512, 90))[:3]

    fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
    mw = int(432 * 0.42)
    m = mark.resize((mw, int(mark.height * mw / mark.width)), Image.LANCZOS)
    fg.alpha_composite(m, ((432 - m.width) // 2, (432 - m.height) // 2))

    for app in ("launcher", "azhal-web"):
        res = os.path.join(apps, app, "res")
        for sub in ("mipmap-xxxhdpi", "drawable-nodpi", "mipmap-anydpi-v26", "values"):
            os.makedirs(os.path.join(res, sub), exist_ok=True)
        icon.resize((192, 192), Image.LANCZOS).save(os.path.join(res, "mipmap-xxxhdpi", "ic_launcher.png"))
        fg.save(os.path.join(res, "drawable-nodpi", "ic_fg.png"))
        with open(os.path.join(res, "mipmap-anydpi-v26", "ic_launcher.xml"), "w", newline="\n") as f:
            f.write('<?xml version="1.0" encoding="utf-8"?>\n'
                    '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
                    '    <background android:drawable="@color/ic_bg" />\n'
                    '    <foreground android:drawable="@drawable/ic_fg" />\n'
                    '</adaptive-icon>\n')
        with open(os.path.join(res, "values", "colors.xml"), "w", newline="\n") as f:
            f.write('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
                    '    <color name="ic_bg">#%02X%02X%02X</color>\n'
                    '    <color name="ink">#0B0B0D</color>\n'
                    '    <color name="sand">#F5F1E8</color>\n'
                    '    <color name="orange">#FF7A1A</color>\n'
                    '    <color name="teal">#1FC8A9</color>\n'
                    '</resources>\n' % bg)

    lw = 520
    logo.resize((lw, int(logo.height * lw / logo.width)), Image.LANCZOS).save(
        os.path.join(apps, "azhal-web", "res", "drawable-nodpi", "logo.png"))

    assets = os.path.join(apps, "launcher", "assets")
    os.makedirs(assets, exist_ok=True)
    for name in ("home", "lock"):
        img = Image.open(os.path.join(WALL, "azhal-%s.png" % name)).convert("RGB")
        img.resize((DW * 3 // 2, DH * 3 // 2), Image.LANCZOS).save(
            os.path.join(assets, name + ".jpg"), quality=92)


if __name__ == "__main__":
    copy_brand(sys.argv[1] if len(sys.argv) > 1 else None)
    make_skin()
    make_wallpapers()
    make_bootanimation()
    make_app_assets()
    print("frame", FW, FH, "display", DW, DH, "origin", OX, OY)
