"""Збирає скриншоти для Google Play (1080×1920) з підписами з «сирих» знімків екрана в docs/play.

Запуск з кореня репозиторію: python3 docs/play/store/make_screens.py
Потрібен Pillow. Результат: docs/play/store/01_*.png … 07_*.png
"""
from pathlib import Path
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[3]
RAW = ROOT / "docs/play"
OUT = Path(__file__).resolve().parent
FONTS = ROOT / "composeApp/src/commonMain/composeResources/font"
W, H = 1080, 1920


def font(name, size):
    return ImageFont.truetype(str(FONTS / name), size)


HEAD = lambda s: font("playfair_bold.ttf", s)
BODY = lambda s: font("comfortaa_bold.ttf", s)

# Оформлення під кожну тему застосунку: верх і низ градієнта, акцент, колір тексту.
THEMES = {
    "neon": ((44, 12, 58), (10, 6, 20), (255, 92, 147), (255, 240, 246)),
    "chicago": ((22, 70, 42), (8, 24, 14), (220, 181, 96), (243, 231, 200)),
    "case": ((70, 52, 34), (28, 20, 12), (233, 90, 70), (245, 236, 214)),
    "cinema": ((92, 16, 24), (24, 6, 8), (217, 173, 85), (241, 228, 198)),
}


def background(theme):
    top, bottom, accent, _ = THEMES[theme]
    bg = Image.new("RGB", (W, H))
    d = ImageDraw.Draw(bg)
    for y in range(H):
        t = y / H
        d.line([(0, y), (W, y)], fill=tuple(int(top[i] * (1 - t) + bottom[i] * t) for i in range(3)))
    # м'яке світло акцентного кольору за телефоном
    glow = Image.new("RGB", (W, H), (0, 0, 0))
    ImageDraw.Draw(glow).ellipse([140, 700, 940, 1700], fill=tuple(c // 3 for c in accent))
    glow = glow.filter(ImageFilter.GaussianBlur(160))
    return ImageChops.add(bg, glow)


def wrap(draw, text, fnt, width):
    lines, cur = [], ""
    for word in text.split():
        test = (cur + " " + word).strip()
        if draw.textlength(test, font=fnt) <= width:
            cur = test
        else:
            lines.append(cur)
            cur = word
    lines.append(cur)
    return lines


def captions(img, theme, title, subtitle, top=120):
    _, _, accent, text = THEMES[theme]
    d = ImageDraw.Draw(img)
    hf, sf = HEAD(96), BODY(42)
    y = top
    for line in wrap(d, title, hf, 960):
        d.text((W / 2, y), line, font=hf, fill=text, anchor="ma")
        y += 112
    d.rounded_rectangle([W / 2 - 60, y + 22, W / 2 + 60, y + 30], 4, fill=accent)
    y += 66
    for line in wrap(d, subtitle, sf, 920):
        d.text((W / 2, y), line, font=sf, fill=text, anchor="ma")
        y += 60
    return y


def phone(img, raw, box, accent, radius=64, bezel=16):
    """Вставляє знімок екрана в рамку телефона. box = (x, y, ширина екрана). Повертає функцію перерахунку координат."""
    x, y, sw = box
    sh = int(sw * raw.height / raw.width)
    screen = raw.resize((sw, sh), Image.LANCZOS)
    # тінь
    shadow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle([x - bezel + 10, y - bezel + 30, x + sw + bezel + 10, y + sh + bezel + 30],
                                             radius + bezel, fill=(0, 0, 0, 170))
    img.paste(Image.new("RGB", img.size, 0), (0, 0), shadow.filter(ImageFilter.GaussianBlur(30)))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([x - bezel, y - bezel, x + sw + bezel, y + sh + bezel], radius + bezel, fill=(14, 14, 16),
                        outline=(70, 70, 76), width=3)
    mask = Image.new("L", (sw, sh), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, sw - 1, sh - 1], radius, fill=255)
    img.paste(screen, (x, y), mask)
    k = sw / raw.width
    return lambda px, py: (x + px * k, y + py * k)


def callout(img, to, rect, label, accent, side="top"):
    """Підсвічує область екрана (rect у координатах сирого знімка) і ставить біля неї підпис-плашку."""
    x0, y0 = to(rect[0], rect[1])
    x1, y1 = to(rect[2], rect[3])
    glow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(glow).rounded_rectangle([x0 - 8, y0 - 8, x1 + 8, y1 + 8], 26, outline=accent + (255,), width=14)
    img.paste(Image.new("RGB", img.size, accent), (0, 0), glow.filter(ImageFilter.GaussianBlur(12)))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([x0 - 8, y0 - 8, x1 + 8, y1 + 8], 26, outline=accent, width=6)
    f = BODY(38)
    tw = d.textlength(label, font=f)
    pw, ph = tw + 64, 78
    cx = min(max((x0 + x1) / 2, pw / 2 + 30), W - pw / 2 - 30)
    py = y0 - 8 - ph - 22 if side == "top" else y1 + 8 + 22
    dark = (16, 10, 14)
    d.rounded_rectangle([cx - pw / 2, py, cx + pw / 2, py + ph], ph / 2, fill=accent)
    # «хвостик» плашки до підсвіченої області
    if side == "top":
        d.polygon([(cx - 18, py + ph - 1), (cx + 18, py + ph - 1), (cx, py + ph + 18)], fill=accent)
    else:
        d.polygon([(cx - 18, py + 1), (cx + 18, py + 1), (cx, py - 18)], fill=accent)
    d.text((cx, py + ph / 2), label, font=f, fill=dark, anchor="mm")


def raw(name):
    return Image.open(RAW / f"screenshot-{name}.png").convert("RGB")


def single(n, slug, theme, raw_name, title, subtitle, mark=None, label=None, side="top"):
    img = background(theme)
    accent = THEMES[theme][2]
    bottom = captions(img, theme, title, subtitle)
    top = max(bottom + 60, 540)
    sw = int((H - top - 40) * 1080 / 1920)
    to = phone(img, raw(raw_name), ((W - sw) // 2, top, sw), accent)
    if mark:
        callout(img, to, mark, label, accent, side)
    img.save(OUT / f"{n:02d}_{slug}.png", optimize=True)


def themes_grid(n):
    img = background("cinema")
    _, _, accent, text = THEMES["cinema"]
    bottom = captions(img, "cinema", "Чотири нуарні теми", "Власник кімнати обирає оформлення для всіх гравців")
    items = [("2_night", "Справа №", "case"), ("1_lobby", "Кіно", "cinema"),
             ("3_day", "Чикаго 1930", "chicago"), ("5_role", "Неонуар", "neon")]
    d = ImageDraw.Draw(img)
    sw = 360
    sh = int(sw * 1920 / 1080)
    top = bottom + 50
    gap_y = (H - top - 2 * sh - 2 * 70) // 2
    for i, (name, title, th) in enumerate(items):
        col, row = i % 2, i // 2
        x = [W // 2 - sw - 50, W // 2 + 50][col]
        y = top + row * (sh + 70 + gap_y)
        phone(img, raw(name), (x, y, sw), THEMES[th][2], radius=34, bezel=10)
        d = ImageDraw.Draw(img)
        d.text((x + sw / 2, y + sh + 26), title, font=BODY(38), fill=THEMES[th][2], anchor="ma")
    img.save(OUT / f"{n:02d}_themes.png", optimize=True)


if __name__ == "__main__":
    single(1, "roles", "neon", "5_role", "Твоя роль — таємниця",
           "Застосунок сам роздає ролі: Мафія, Дон, Шериф, Лікар, Маніяк та інші",
           (110, 1124, 970, 1580), "Свою роль бачиш лише ти", side="bottom")
    single(2, "chat", "chicago", "4_chat", "Сперечайтеся в чаті",
           "Загальний чат удень і таємний чат мафії вночі",
           (74, 1520, 864, 1756), "Уночі — таємний чат мафії")
    themes_grid(3)
    single(4, "host", "case", "2_night", "Ведучий — застосунок",
           "Сам оголошує ніч і день, рахує голоси й стежить за таймером. Або ведучим стане хтось із вас",
           (160, 640, 1000, 1000), "Ніч, день і таймери — автоматично", side="bottom")
    single(5, "vote", "neon", "6_vote", "Відкрите голосування",
           "Усі бачать, хто за кого. Нічия — захист і переголосування",
           (110, 1200, 970, 1660), "Голоси видно всім")
    single(6, "lobby", "cinema", "1_lobby", "Компанія за хвилину",
           "Створи кімнату й надішли друзям 5-значний код. Від 4 до 20 гравців",
           (575, 430, 975, 540), "Код кімнати", side="bottom")
    single(7, "devices", "chicago", "3_day", "Грайте з будь-якого пристрою",
           "Android, Mac і браузер в одній кімнаті. Друзі з iPhone — через сайт")
