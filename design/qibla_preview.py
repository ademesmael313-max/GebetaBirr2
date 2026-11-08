#!/usr/bin/env python3
"""Renders a design preview of the GebetaBirr Qibla compass screen.

Geometry, colours and copy mirror `QiblaScreen.kt`, `QiblaCompassPanels.kt` and
`QiblaCompassDial.kt` so the preview stays honest to the Compose implementation.
All layout constants are in dp (393 x 852 canvas), the same units used in Compose.

    python3 design/qibla_preview.py

Requires Pillow and numpy. Output: design/qibla-compass-preview.png
"""

import math
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "qibla-compass-preview.png")

FONT_DIR = "/usr/share/fonts/truetype/dejavu"
FONT = os.path.join(FONT_DIR, "DejaVuSans.ttf")
FONT_BOLD = os.path.join(FONT_DIR, "DejaVuSans-Bold.ttf")

S = 2.6  # supersampling factor

W, H = 393, 852

THEMES = {
    "dark": dict(
        bg="#101814", surface="#151F19", outline="#7E8D83", onSurface="#E1EBE4",
        onSurfaceVariant="#B7C5BB", primary="#8DD8B7", primaryContainer="#00513B",
        onPrimaryContainer="#B5F0D0", secondaryContainer="#5B450D",
        onSecondaryContainer="#F6E3AC",
        heroTop="#0C2A20", heroBottom="#07150F", heroBorder="#2C6A52",
        heroText="#F1F7F2", heroMuted="#A9C2B4", dialCenter="#123C2D", dialEdge="#081E15",
        dialRing="#2F6D55", tickMajor="#EAF4ED", tickMinor="#8FAEA0", labelMuted="#9BB8A9",
        gold="#E9C66E", goldBright="#FFD54F", hubFill="#0E3125", hubBorder="#3B7C62",
        kaabaBody="#101512",
    ),
    "light": dict(
        bg="#F5F7F2", surface="#FFFEFB", outline="#8E9E94", onSurface="#17251E",
        onSurfaceVariant="#526259", primary="#006B4F", primaryContainer="#D3EFE3",
        onPrimaryContainer="#0E3829", secondaryContainer="#F7E9C6",
        onSecondaryContainer="#3A2A05" ,
        heroTop="#F1F8F3", heroBottom="#DDEDE3", heroBorder="#B9D6C6",
        heroText="#10231A", heroMuted="#4F6A5C", dialCenter="#FFFFFF", dialEdge="#E4F0E7",
        dialRing="#BFD8CB", tickMajor="#1E3A2C", tickMinor="#9BB3A6", labelMuted="#6F887A",
        gold="#79520A", goldBright="#C88A2B", hubFill="#FFFFFF", hubBorder="#CBE0D4",
        kaabaBody="#1B211D",
    ),
}


def rgba(hex_color, alpha=1.0):
    h = hex_color.lstrip("#")
    r, g, b = (int(h[i:i + 2], 16) for i in (0, 2, 4))
    return (r, g, b, int(round(alpha * 255)))


def px(v):
    return v * S


def font(size, bold=False):
    return ImageFont.truetype(FONT_BOLD if bold else FONT, int(round(size * S)))


class Canvas:
    def __init__(self, img):
        self.img = img
        self.d = ImageDraw.Draw(img, "RGBA")

    def text(self, xy, s, size, color, bold=False, anchor="la", tracking=0.0):
        f = font(size, bold)
        x, y = px(xy[0]), px(xy[1])
        if tracking <= 0:
            self.d.text((x, y), s, font=f, fill=color, anchor=anchor)
            return
        gap = size * tracking * S
        widths = [self.d.textlength(ch, font=f) for ch in s]
        total = sum(widths) + gap * max(0, len(s) - 1)
        if anchor[0] == "m":
            x -= total / 2
        elif anchor[0] == "r":
            x -= total
        for ch, width in zip(s, widths):
            self.d.text((x, y), ch, font=f, fill=color, anchor="l" + anchor[1])
            x += width + gap

    def measure(self, s, size, bold=False, tracking=0.0):
        f = font(size, bold)
        w = sum(self.d.textlength(ch, font=f) for ch in s)
        if tracking > 0:
            w += size * tracking * len(s) * S
        return w / S

    def wrap(self, s, size, max_width, bold=False):
        words, lines, current = s.split(), [], ""
        for word in words:
            candidate = (current + " " + word).strip()
            if self.measure(candidate, size, bold) <= max_width or not current:
                current = candidate
            else:
                lines.append(current)
                current = word
        if current:
            lines.append(current)
        return lines

    @staticmethod
    def _min_alpha(*colors):
        return min((c[3] for c in colors if c is not None), default=255)

    def _paint(self, fn, *colors):
        """Draws through a transparent layer when any colour is translucent."""
        if self._min_alpha(*colors) >= 250:
            fn(self.d)
            return
        layer = Image.new("RGBA", self.img.size, (0, 0, 0, 0))
        fn(ImageDraw.Draw(layer, "RGBA"))
        self.img.alpha_composite(layer)
        self.d = ImageDraw.Draw(self.img, "RGBA")

    def rounded(self, box, radius, fill=None, outline=None, width=1.0):
        self._paint(
            lambda d: d.rounded_rectangle(
                [px(box[0]), px(box[1]), px(box[2]), px(box[3])],
                radius=px(radius), fill=fill, outline=outline,
                width=max(1, int(px(width))) if outline else 0,
            ), fill, outline)

    def ellipse(self, cx, cy, rx, ry=None, fill=None, outline=None, width=1.0):
        ry = rx if ry is None else ry
        self._paint(
            lambda d: d.ellipse(
                [px(cx - rx), px(cy - ry), px(cx + rx), px(cy + ry)],
                fill=fill, outline=outline,
                width=max(1, int(px(width))) if outline else 0,
            ), fill, outline)

    def line(self, p1, p2, color, width=1.0):
        self._paint(
            lambda d: d.line([px(p1[0]), px(p1[1]), px(p2[0]), px(p2[1])],
                             fill=color, width=max(1, int(px(width)))), color)

    def poly(self, points, fill):
        pxs = [(px(x), px(y)) for x, y in points]
        self._paint(lambda d: d.polygon(pxs, fill=fill), fill)

    def arc(self, cx, cy, radius, start, sweep, color, width):
        self._paint(
            lambda d: d.arc([px(cx - radius), px(cy - radius),
                             px(cx + radius), px(cy + radius)],
                            start=start, end=start + sweep, fill=color,
                            width=max(1, int(px(width)))), color)


def rounded_gradient(img, box, radius, top, bottom, border=None):
    x0, y0, x1, y1 = box
    w, h = int(px(x1 - x0)), int(px(y1 - y0))
    grad = np.zeros((h, w, 4), dtype=np.uint8)
    t = np.linspace(0, 1, h)[:, None]
    for i in range(4):
        grad[..., i] = (top[i] * (1 - t) + bottom[i] * t).astype(np.uint8)
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        [0, 0, w - 1, h - 1], radius=int(px(radius)), fill=255
    )
    layer = Image.fromarray(grad, "RGBA")
    layer.putalpha(mask)
    img.alpha_composite(layer, (int(px(x0)), int(px(y0))))
    if border:
        layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
        ImageDraw.Draw(layer, "RGBA").rounded_rectangle(
            [px(x0), px(y0), px(x1), px(y1)], radius=px(radius),
            outline=border, width=max(1, int(px(1))),
        )
        img.alpha_composite(layer)


def radial_disc(img, center, radius, inner, outer, focus_shift=-0.28, spread=1.45):
    cx, cy = px(center[0]), px(center[1])
    r = px(radius)
    size = int(r * 2)
    yy, xx = np.mgrid[0:size, 0:size]
    dist = np.sqrt((xx - size / 2) ** 2 + (yy - size / 2) ** 2)
    focus_y = size / 2 + focus_shift * r
    grad_d = np.sqrt((xx - size / 2) ** 2 + (yy - focus_y) ** 2) / (spread * r)
    t = np.clip(grad_d, 0, 1)[..., None]
    arr = np.array(inner, dtype=float) * (1 - t) + np.array(outer, dtype=float) * t
    arr[..., 3] = np.where(dist <= r, 255, 0)
    layer = Image.fromarray(arr.astype(np.uint8), "RGBA")
    img.alpha_composite(layer, (int(cx - r), int(cy - r)))


def polar(center, degrees, distance):
    rad = math.radians(degrees)
    return center[0] + math.sin(rad) * distance, center[1] - math.cos(rad) * distance


CARDINALS = [(0, "N"), (45, "NE"), (90, "E"), (135, "SE"),
             (180, "S"), (225, "SW"), (270, "W"), (315, "NW")]


def compass_point(deg):
    points = ["N", "NE", "E", "SE", "S", "SW", "W", "NW"]
    return points[int(((deg % 360) + 22.5) / 45) % 8]


def draw_dial(img, center, radius, c, heading, bearing, aligned, caption):
    cv = Canvas(img)

    for i in range(9, 0, -1):
        cv.ellipse(center[0], center[1], radius + i * 2,
                   outline=rgba(c["goldBright"] if aligned else c["gold"],
                                0.022 if aligned else 0.012))

    radial_disc(img, center, radius, rgba(c["dialCenter"]), rgba(c["dialEdge"]))
    cv = Canvas(img)
    cv.ellipse(center[0], center[1], radius, outline=rgba(c["dialRing"], 0.75))
    cv.ellipse(center[0], center[1], radius - 6, outline=rgba(c["dialRing"], 0.30))

    tick_outer = radius - 11
    for i in range(72):
        deg = i * 5 - heading
        major, mid = i % 6 == 0, i % 2 == 0
        length = 14 if major else (8 if mid else 4.5)
        color = (rgba(c["tickMajor"], 0.9) if major
                 else rgba(c["tickMinor"], 0.7 if mid else 0.4))
        cv.line(polar(center, deg, tick_outer - length),
                polar(center, deg, tick_outer), color, 2 if major else 1)

    for deg, label in CARDINALS:
        pos = polar(center, deg - heading, radius - 50)
        if deg == 0:
            cv.text(pos, label, 17, rgba(c["goldBright"]), bold=True, anchor="mm")
        elif len(label) > 1:
            cv.text(pos, label, 8.5, rgba(c["labelMuted"], 0.85), anchor="mm")
        else:
            cv.text(pos, label, 13, rgba(c["tickMajor"]), bold=True, anchor="mm")

    for step in range(1, 12):
        deg = step * 30
        if deg % 90 == 0:
            continue
        cv.text(polar(center, deg - heading, radius - 34), str(deg), 7,
                rgba(c["labelMuted"], 0.55), anchor="mm")

    # fixed phone-heading marker at 12 o'clock
    cv.poly([
        (center[0], center[1] - radius + 13),
        (center[0] - 7, center[1] - radius + 2),
        (center[0] + 7, center[1] - radius + 2),
    ], fill=rgba(c["goldBright"] if aligned else c["heroText"], 1.0 if aligned else 0.85))

    # needle: centre -> just inside the tick ring
    needle_deg = (bearing - heading) % 360
    tip = polar(center, needle_deg, radius - 70)
    perp = (math.cos(math.radians(needle_deg)), math.sin(math.radians(needle_deg)))

    glow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(glow).line(
        [px(center[0]), px(center[1]), px(tip[0]), px(tip[1])],
        fill=rgba(c["gold"], 0.30 if aligned else 0.18), width=int(px(13)))
    img.alpha_composite(glow)
    cv = Canvas(img)
    cv.poly([
        (center[0] + perp[0] * 4.5, center[1] + perp[1] * 4.5),
        (tip[0] + perp[0] * 1.4, tip[1] + perp[1] * 1.4),
        (tip[0], tip[1]),
        (tip[0] - perp[0] * 1.4, tip[1] - perp[1] * 1.4),
        (center[0] - perp[0] * 4.5, center[1] - perp[1] * 4.5),
    ], fill=rgba(c["goldBright"] if aligned else c["gold"]))

    # Kaaba badge parked at the needle tip
    cv.ellipse(tip[0], tip[1], 11.5, fill=rgba(c["gold"], 0.22))
    cv.ellipse(tip[0], tip[1], 9, fill=rgba(c["goldBright"]))
    half = 5
    cv.poly([(tip[0] - half, tip[1] - half), (tip[0] + half, tip[1] - half),
             (tip[0] + half, tip[1] + half), (tip[0] - half, tip[1] + half)],
            fill=rgba(c["kaabaBody"]))
    cv.poly([(tip[0] - half, tip[1] - half + 2.2), (tip[0] + half, tip[1] - half + 2.2),
             (tip[0] + half, tip[1] - half + 3.8), (tip[0] - half, tip[1] - half + 3.8)],
            fill=rgba(c["gold"]))

    # centre hub with live heading
    hub_r = max(34, min(48, 0.28 * radius))
    if aligned:
        cv.ellipse(center[0], center[1], hub_r + 6, fill=rgba(c["gold"], 0.16))
    cv.ellipse(center[0], center[1], hub_r, fill=rgba(c["hubFill"]),
               outline=rgba(c["gold"] if aligned else c["hubBorder"]), width=1.5)
    cv.text((center[0], center[1] + hub_r * 0.10), f"{int(round(heading)) % 360}°",
            hub_r * 0.58, rgba(c["heroText"]), bold=True, anchor="mm")
    cv.text((center[0], center[1] + hub_r * 0.62), compass_point(heading),
            hub_r * 0.24, rgba(c["gold"] if aligned else c["heroMuted"]), bold=True,
            anchor="mm")
    cv.text((center[0], center[1] - hub_r * 0.46), caption, hub_r * 0.17,
            rgba(c["heroMuted"], 0.75), anchor="mm", tracking=0.04)

    if aligned:
        cv.ellipse(center[0], center[1], radius + 4,
                   outline=rgba(c["goldBright"], 0.35), width=2)


def draw_screen(theme="dark", heading=24.0, aligned=False):
    c = THEMES[theme]
    bearing = 4.6           # Qibla bearing from Addis Ababa
    distance = 1388.2

    img = Image.new("RGBA", (int(px(W)), int(px(H))), rgba(c["bg"]))
    cv = Canvas(img)

    # ---- top app bar ---------------------------------------------------------------
    cv.line((28, 36), (38, 26), rgba(c["onSurface"]), 2)
    cv.line((28, 36), (38, 46), rgba(c["onSurface"]), 2)
    cv.text((56, 22), "Qibla locator", 20, rgba(c["onSurface"]), bold=True)
    cv.text((56, 50), "Al-Kaaba · Makkah", 11, rgba(c["onSurfaceVariant"]))

    # ---- hero card -----------------------------------------------------------------
    hx0, hy0, hx1 = 16, 78, 377
    pad = 18
    dial = hx1 - hx0 - pad * 2
    hero_h = pad + 40 + 6 + dial + 8 + 46 + pad
    rounded_gradient(img, (hx0, hy0, hx1, hy0 + hero_h), 32,
                     rgba(c["heroTop"]), rgba(c["heroBottom"]),
                     border=rgba(c["heroBorder"], 0.55))
    cv = Canvas(img)

    cv.text((hx0 + pad, hy0 + pad), "QIBLA DIRECTION", 11, rgba(c["heroMuted"]),
            bold=True, tracking=0.14)
    cv.text((hx0 + pad, hy0 + pad + 19), "Al-Kaaba · Makkah", 12, rgba(c["heroText"], 0.72))

    badge_label = "ON QIBLA" if aligned else "LIVE"
    badge_text_w = cv.measure(badge_label, 10, True, 0.1)
    badge_w = badge_text_w + (30 if aligned else 34)
    bx1 = hx1 - pad
    bx0 = bx1 - badge_w
    cv.rounded((bx0, hy0 + pad + 1, bx1, hy0 + pad + 27), 13,
               fill=rgba(c["gold"]) if aligned else rgba(c["heroText"], 0.08))
    dot_c = rgba(c["heroBottom"]) if aligned else rgba(c["gold"])
    if aligned:
        cv.line((bx0 + 11, hy0 + pad + 14), (bx0 + 15, hy0 + pad + 19), dot_c, 2)
        cv.line((bx0 + 15, hy0 + pad + 19), (bx0 + 22, hy0 + pad + 9), dot_c, 2)
        cv.text((bx0 + 27, hy0 + pad + 14), badge_label, 10, rgba(c["heroBottom"]),
                bold=True, tracking=0.1)
    else:
        cv.ellipse(bx0 + 14, hy0 + pad + 14, 3, fill=dot_c)
        cv.text((bx0 + 22, hy0 + pad + 14), badge_label, 10,
                rgba(c["heroText"], 0.85), bold=True, tracking=0.1)

    dial_cx = (hx0 + hx1) / 2
    dial_cy = hy0 + pad + 40 + 6 + dial / 2
    draw_dial(img, (dial_cx, dial_cy), dial / 2, c, heading, bearing, aligned, "HEADING")
    cv = Canvas(img)

    ry = hy0 + pad + 40 + 6 + dial + 8
    cv.text((hx0 + pad, ry), "BEARING", 11, rgba(c["heroMuted"]), bold=True, tracking=0.12)
    cv.text((hx0 + pad, ry + 18), f"{int(round(bearing)) % 360}°", 26,
            rgba(c["heroText"]), bold=True)
    cv.text((hx0 + pad + 46, ry + 27), compass_point(bearing), 14, rgba(c["gold"]), bold=True)
    cv.line((hx0 + 186, ry + 8), (hx0 + 186, ry + 40), rgba(c["heroBorder"], 0.6))
    cv.text((hx0 + 200, ry), "DISTANCE", 11, rgba(c["heroMuted"]), bold=True, tracking=0.12)
    cv.text((hx0 + 200, ry + 16), f"{distance:,.0f} km", 20, rgba(c["heroText"]), bold=True)

    # ---- guidance banner -----------------------------------------------------------
    y = hy0 + hero_h + 14
    delta = ((bearing - heading + 540) % 360) - 180
    turn = abs(int(round(delta)))
    if aligned:
        bg_c, fg_c = c["primaryContainer"], c["onPrimaryContainer"]
        title = "You are facing the Qibla"
        sub = "Hold steady — the arrow is centred on the Kaaba."
        badge = "0°"
    else:
        bg_c, fg_c = c["secondaryContainer"], c["onSecondaryContainer"]
        title = f"Turn {'right' if delta > 0 else 'left'} {turn}°"
        sub = "Keep the phone flat and rotate until the gold needle points up."
        badge = f"{turn}°"

    badge_w = cv.measure(badge, 15, True) + 20
    text_x = 16 + 16 + 40 + 12
    text_max = 377 - 16 - badge_w - 12 - text_x
    sub_lines = cv.wrap(sub, 10.5, text_max)
    banner_h = 18 + 22 + 3 + len(sub_lines) * 14 + 16
    cv.rounded((16, y, 377, y + banner_h), 22, fill=rgba(bg_c))
    cv.ellipse(52, y + banner_h / 2, 20, fill=rgba(fg_c, 0.12))

    icon_cy = y + banner_h / 2
    if aligned:
        cv.line((44, icon_cy), (49, icon_cy + 6), rgba(fg_c), 2.4)
        cv.line((49, icon_cy + 6), (61, icon_cy - 8), rgba(fg_c), 2.4)
    else:
        if delta > 0:
            cv.arc(52, icon_cy, 9, 300, 200, rgba(fg_c), 2.4)
            tip = polar((52, icon_cy), 300, 9)
        else:
            cv.arc(52, icon_cy, 9, 120, 200, rgba(fg_c), 2.4)
            tip = polar((52, icon_cy), 300, 9)
        cv.ellipse(tip[0], tip[1], 2.4, fill=rgba(fg_c))

    cv.text((text_x, y + 19), title, 16, rgba(fg_c), bold=True)
    for index, line_text in enumerate(sub_lines):
        cv.text((text_x, y + 44 + index * 14), line_text, 10.5, rgba(fg_c, 0.78))

    cv.rounded((377 - 16 - badge_w, icon_cy - 15, 377 - 16, icon_cy + 15), 14,
               fill=rgba(fg_c, 0.10))
    cv.text((377 - 16 - badge_w / 2, icon_cy), badge, 15, rgba(fg_c), bold=True, anchor="mm")

    # ---- metric tiles --------------------------------------------------------------
    y += banner_h + 14
    tiles = [
        ("HEADING", f"{int(round(heading)) % 360}°", compass_point(heading)),
        ("COMPASS", "High", "Sensor"),
        ("GPS", "±12 m", "Location"),
    ]
    tile_w = (361 - 20) / 3
    for index, (label, value, caption) in enumerate(tiles):
        x0 = 16 + index * (tile_w + 10)
        cv.rounded((x0, y, x0 + tile_w, y + 68), 18, fill=rgba(c["surface"]),
                   outline=rgba(c["outline"], 0.14))
        cv.text((x0 + 12, y + 12), label, 10, rgba(c["onSurfaceVariant"]),
                bold=True, tracking=0.08)
        cv.text((x0 + 12, y + 30), value, 17, rgba(c["onSurface"]), bold=True)
        cv.text((x0 + 12, y + 50), caption, 10, rgba(c["onSurfaceVariant"], 0.8))

    # ---- refresh button + privacy footer -------------------------------------------
    y += 68 + 14
    cv.rounded((16, y, 377, y + 52), 16, outline=rgba(c["outline"], 0.6), width=1.2)
    label = "Refresh location"
    label_w = cv.measure(label, 14, True)
    start = (W - (18 + 8 + label_w)) / 2
    cv.ellipse(start + 8, y + 26, 6.5, outline=rgba(c["primary"]), width=1.6)
    cv.ellipse(start + 8, y + 26, 2, fill=rgba(c["primary"]))
    cv.text((start + 26, y + 26), label, 14, rgba(c["primary"]), bold=True, anchor="lm")

    footer_y = y + 52 + 14
    cv.text((W / 2, footer_y), "Your location stays on this device. The compass only",
            10, rgba(c["onSurfaceVariant"]), anchor="mm")
    cv.text((W / 2, footer_y + 14), "reads the magnetometer.",
            10, rgba(c["onSurfaceVariant"]), anchor="mm")

    # rounded phone shell
    shell = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(shell).rounded_rectangle(
        [0, 0, img.size[0] - 1, img.size[1] - 1], radius=int(px(34)),
        outline=rgba(c["outline"], 0.35), width=int(px(2)))
    img.alpha_composite(shell)
    return img


def build():
    screens = [
        ("Aiming · dark", dict(theme="dark", heading=24, aligned=False)),
        ("Aligned · dark", dict(theme="dark", heading=5, aligned=True)),
        ("Aiming · light", dict(theme="light", heading=130, aligned=False)),
    ]
    gap, margin, header_h, caption_h = 26, 30, 92, 30
    phone_w, phone_h = int(px(W)), int(px(H))
    sheet = Image.new(
        "RGBA",
        (int(px(margin * 2 + W * len(screens) + gap * (len(screens) - 1))),
         int(px(header_h + H + caption_h))),
        (11, 15, 13, 255),
    )
    cv = Canvas(sheet)
    cv.text((margin, header_h - 52), "GebetaBirr  ·  Qibla compass", 21,
            (241, 247, 242, 255), bold=True)
    cv.text((margin, header_h - 22),
            "Live magnetometer dial  ·  gold Kaaba needle  ·  alignment feedback",
            11, (146, 172, 156, 255))

    for i, (caption, kwargs) in enumerate(screens):
        phone = draw_screen(**kwargs)
        sheet.alpha_composite(phone, (int(px(margin + i * (W + gap))), int(px(header_h))))
        cv = Canvas(sheet)
        cv.text((margin + i * (W + gap) + W / 2, header_h + H + 14), caption, 11.5,
                (190, 208, 197, 255), bold=True, anchor="mm")

    sheet = sheet.convert("RGB")
    sheet = sheet.resize((sheet.width // 2, sheet.height // 2), Image.LANCZOS)
    sheet.save(OUT, quality=95)
    print("wrote", OUT, sheet.size)


if __name__ == "__main__":
    build()
