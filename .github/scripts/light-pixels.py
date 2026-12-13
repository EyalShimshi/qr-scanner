#!/usr/bin/env python3
"""Whether a part of the screen has light pixels: text and icons on the dark theme must be light.

Usage: light-pixels.py <screen.raw> <x1> <y1> <x2> <y2>
<screen.raw> is `adb exec-out screencap` without -p: width and height (little-endian 32-bit), the
pixel format, on newer Android versions the color space, then RGBA bytes. Exits 1 when fewer than
MIN_LIGHT pixels in the rectangle are light.
"""
import struct
import sys

LIGHT = 150  # Luminance 0-255; the dark theme's backgrounds are about 20, its text about 230.
MIN_LIGHT = 6


def main() -> int:
    path, x1, y1, x2, y2 = sys.argv[1], *map(int, sys.argv[2:6])
    with open(path, "rb") as f:
        data = f.read()
    width, height = struct.unpack_from("<II", data, 0)
    header = len(data) - width * height * 4
    if header not in (12, 16):
        print(f"Unexpected screenshot: {width}x{height}, {len(data)} bytes")
        return 2
    light = 0
    brightest = 0
    for y in range(max(0, y1), min(height, y2)):
        row = header + y * width * 4
        for x in range(max(0, x1), min(width, x2)):
            r, g, b = data[row + x * 4], data[row + x * 4 + 1], data[row + x * 4 + 2]
            luminance = (2126 * r + 7152 * g + 722 * b) // 10000
            brightest = max(brightest, luminance)
            if luminance >= LIGHT:
                light += 1
    print(f"[{x1},{y1}][{x2},{y2}]: {light} light pixels, brightest {brightest}")
    return 0 if light >= MIN_LIGHT else 1


if __name__ == "__main__":
    sys.exit(main())
