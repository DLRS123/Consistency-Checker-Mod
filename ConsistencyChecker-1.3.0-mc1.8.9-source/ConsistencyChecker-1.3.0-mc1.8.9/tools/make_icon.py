#!/usr/bin/env python3
"""Generate the 128 px mod-list icon (a stylised arrival-probability chart)."""

from pathlib import Path

from PIL import Image, ImageDraw


def main() -> None:
    size = 512
    img = Image.new("RGBA", (size, size), (8, 15, 23, 255))
    px = img.load()
    for y in range(size):
        for x in range(size):
            glow = max(0.0, 1.0 - ((x - 150) ** 2 + (y - 110) ** 2) ** 0.5 / 420.0)
            px[x, y] = (
                int(7 + 11 * glow),
                int(14 + 30 * glow),
                int(22 + 42 * glow),
                255,
            )
    draw = ImageDraw.Draw(img, "RGBA")
    draw.rounded_rectangle((20, 20, 492, 492), radius=72, outline=(49, 86, 106, 255), width=9)
    draw.rounded_rectangle((36, 36, 476, 476), radius=58, outline=(85, 228, 242, 110), width=3)

    # Grid
    left, right, top, bottom = 94, 434, 112, 404
    for i in range(5):
        y = top + (bottom - top) * i // 4
        draw.line((left, y, right, y), fill=(130, 190, 210, 55), width=3)
    draw.line((left, top, left, bottom), fill=(130, 190, 210, 135), width=4)
    draw.line((left, bottom, right, bottom), fill=(130, 190, 210, 135), width=4)

    values = [1.0, 0.93, 0.84, 0.64, 0.58, 0.50, 0.43, 0.36, 0.31, 0.26]
    points = []
    for i, value in enumerate(values):
        x = left + (right - left) * i // (len(values) - 1)
        y = bottom - int((bottom - top) * value)
        points.append((x, y))
    # Glow, crisp line, point cores
    draw.line(points, fill=(77, 230, 246, 55), width=32, joint="curve")
    draw.line(points, fill=(87, 231, 245, 255), width=14, joint="curve")
    for x, y in points:
        draw.ellipse((x - 13, y - 13, x + 13, y + 13), fill=(28, 169, 193, 255))
        draw.ellipse((x - 7, y - 7, x + 7, y + 7), fill=(241, 254, 255, 255))
    # Header accent
    draw.rounded_rectangle((64, 62, 154, 72), radius=5, fill=(85, 228, 242, 255))
    draw.rounded_rectangle((168, 62, 252, 72), radius=5, fill=(145, 185, 210, 160))
    out = img.resize((128, 128), Image.Resampling.LANCZOS)
    target = Path(__file__).resolve().parents[1] / "src/main/resources/submergedparkour.png"
    out.save(target)
    print(target)


if __name__ == "__main__":
    main()
