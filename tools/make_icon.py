from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont


ROOT = Path(__file__).resolve().parents[1]
SIZE = 1024


def diagonal_gradient(size: int) -> Image.Image:
    y, x = np.mgrid[0:size, 0:size]
    t = (x + y) / (2.0 * (size - 1))
    start = np.array([59, 130, 246], dtype=float)
    end = np.array([29, 78, 216], dtype=float)
    rgb = start[None, None, :] * (1 - t[..., None]) + end[None, None, :] * t[..., None]
    # Soft highlight in the upper-left corner
    d = np.sqrt((x - size * 0.22) ** 2 + (y - size * 0.16) ** 2) / (size * 0.72)
    highlight = np.clip(1.0 - d, 0, 1) ** 2 * 28
    rgb = np.clip(rgb + highlight[..., None], 0, 255)
    alpha = np.full((size, size), 255, dtype=np.uint8)
    return Image.fromarray(np.dstack([rgb.astype(np.uint8), alpha]), "RGBA")


def rounded_mask(size: int, box: tuple[int, int, int, int], radius: int) -> Image.Image:
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).rounded_rectangle(box, radius=radius, fill=255)
    return mask


def wavy_line(draw: ImageDraw.ImageDraw, x: float, top: float, bottom: float, amplitude: float,
              width: int, fill) -> None:
    points = []
    steps = 44
    for i in range(steps + 1):
        t = i / steps
        y = top + (bottom - top) * t
        points.append((x + np.sin(t * np.pi * 2.2) * amplitude * (1 - 0.25 * t), y))
    draw.line(points, fill=fill, width=width, joint="curve")


def main() -> None:
    size = SIZE
    image = diagonal_gradient(size)
    mask = rounded_mask(size, (28, 28, size - 28, size - 28), 226)
    image.putalpha(mask)

    # Inner translucent border
    border = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    bd = ImageDraw.Draw(border)
    bd.rounded_rectangle((42, 42, size - 42, size - 42), radius=214, outline=(255, 255, 255, 46), width=10)
    image = Image.alpha_composite(image, border)

    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)

    # Curly braces
    font_path = r"C:\Windows\Fonts\segoeuib.ttf"
    brace_font = ImageFont.truetype(font_path, 470)
    d.text((150, 520), "{", font=brace_font, fill=(255, 255, 255, 228), anchor="mm")
    d.text((874, 520), "}", font=brace_font, fill=(255, 255, 255, 228), anchor="mm")

    # Steam
    steam_color = (253, 186, 116, 255)
    wavy_line(d, 432, 300, 128, 18, 26, steam_color)
    wavy_line(d, 512, 280, 100, 22, 28, steam_color)
    wavy_line(d, 592, 300, 128, 18, 26, steam_color)

    # Saucer
    white = (255, 255, 255, 255)
    d.ellipse((268, 672, 756, 778), fill=white)
    # Handle
    d.ellipse((602, 438, 794, 620), outline=white, width=56)
    # Cup body
    d.rounded_rectangle((330, 360, 694, 700), radius=96, fill=white)
    # Re-draw saucer top to sit behind the cup base visually
    d.ellipse((284, 684, 740, 774), fill=white)
    d.rounded_rectangle((330, 360, 694, 688), radius=96, fill=white)

    # Soft shadow under saucer
    shadow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    sd.ellipse((250, 760, 780, 820), fill=(13, 35, 92, 95))
    shadow = shadow.filter(ImageFilter.GaussianBlur(18))

    image = Image.alpha_composite(image, shadow)
    image = Image.alpha_composite(image, layer)

    # Downsample for crisp antialiasing
    final = image.resize((512, 512), Image.LANCZOS)
    icons = ROOT / "resources" / "icons"
    assets = ROOT / "assets"
    icons.mkdir(parents=True, exist_ok=True)
    assets.mkdir(parents=True, exist_ok=True)
    final.save(icons / "app.png")
    final.save(assets / "app_icon_512.png")
    final.resize((256, 256), Image.LANCZOS).save(assets / "app_icon_256.png")
    image.save(assets / "app.ico", format="ICO", sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])
    print("icon written")


if __name__ == "__main__":
    main()
