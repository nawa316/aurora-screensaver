#!/usr/bin/env python3
"""Render the Aurora Screensaver launcher icon as PNG, no third-party deps."""

import math
import os
import struct
import sys
import zlib

BG_A = (79, 140, 255)   # blue
BG_B = (146, 84, 246)   # violet

DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}


def clamp(value, low=0.0, high=1.0):
    if value < low:
        return low
    if value > high:
        return high
    return value


def segment_distance(px, py, x1, y1, x2, y2):
    dx = x2 - x1
    dy = y2 - y1
    denom = dx * dx + dy * dy
    if denom == 0.0:
        return math.hypot(px - x1, py - y1)
    t = clamp(((px - x1) * dx + (py - y1) * dy) / denom)
    return math.hypot(px - (x1 + t * dx), py - (y1 + t * dy))


def write_png(path, width, height, pixels):
    raw = bytearray()
    for y in range(height):
        raw.append(0)
        raw.extend(pixels[y * width * 4:(y + 1) * width * 4])

    def chunk(kind, data):
        return (struct.pack(">I", len(data)) + kind + data
                + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF))

    out = b"\x89PNG\r\n\x1a\n"
    out += chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
    out += chunk(b"IDAT", zlib.compress(bytes(raw), 9))
    out += chunk(b"IEND", b"")
    with open(path, "wb") as handle:
        handle.write(out)


def render(size):
    scale = float(size)
    pixels = bytearray(size * size * 4)
    cx = cy = scale / 2.0
    radius = scale * 0.475
    ring_radius = scale * 0.265
    ring_half = max(1.0, scale * 0.017)
    hour_len = scale * 0.135
    minute_len = scale * 0.205
    hour_half = max(1.0, scale * 0.023)
    minute_half = max(1.0, scale * 0.017)
    dot_radius = max(1.0, scale * 0.018)
    tick_radius = max(0.8, scale * 0.012)
    tick_ring = scale * 0.225

    def endpoint(angle_deg, length):
        angle = math.radians(angle_deg)
        return cx + math.sin(angle) * length, cy - math.cos(angle) * length

    hour_x, hour_y = endpoint(305.0, hour_len)   # 10:10 looks balanced
    minute_x, minute_y = endpoint(60.0, minute_len)
    ticks = [endpoint(angle, tick_ring) for angle in (0.0, 90.0, 180.0, 270.0)]

    for y in range(size):
        fy = y + 0.5
        row = y * size * 4
        for x in range(size):
            fx = x + 0.5
            index = row + x * 4
            distance = math.hypot(fx - cx, fy - cy)

            alpha = clamp(radius - distance + 0.5)
            if alpha <= 0.0:
                continue

            t = clamp(((fx / scale) + (fy / scale)) * 0.5)
            r = BG_A[0] + (BG_B[0] - BG_A[0]) * t
            g = BG_A[1] + (BG_B[1] - BG_A[1]) * t
            b = BG_A[2] + (BG_B[2] - BG_A[2]) * t

            highlight = clamp(1.0 - distance / radius) ** 2 * 0.16
            r = min(255.0, r + 255.0 * highlight)
            g = min(255.0, g + 255.0 * highlight)
            b = min(255.0, b + 255.0 * highlight)

            border = clamp(1.1 - abs(distance - radius * 0.93)) * 0.30
            ring = clamp(ring_half + 0.5 - abs(distance - ring_radius))
            hour = clamp(hour_half + 0.5 - segment_distance(
                fx, fy, cx, cy, hour_x, hour_y))
            minute = clamp(minute_half + 0.5 - segment_distance(
                fx, fy, cx, cy, minute_x, minute_y))
            dot = clamp(dot_radius + 0.5 - distance)

            tick = 0.0
            for tick_x, tick_y in ticks:
                tick = max(tick, clamp(
                    tick_radius + 0.5 - math.hypot(fx - tick_x, fy - tick_y)))

            white = max(ring, hour, minute, dot, tick)
            if white > 0.0:
                r = r * (1.0 - white) + 255.0 * white
                g = g * (1.0 - white) + 255.0 * white
                b = b * (1.0 - white) + 255.0 * white
            if border > 0.0:
                r = r * (1.0 - border) + 255.0 * border
                g = g * (1.0 - border) + 255.0 * border
                b = b * (1.0 - border) + 255.0 * border

            pixels[index] = int(r)
            pixels[index + 1] = int(g)
            pixels[index + 2] = int(b)
            pixels[index + 3] = int(alpha * 255.0)

    return pixels


def main():
    res_dir = sys.argv[1] if len(sys.argv) > 1 else "res"
    for name, size in DENSITIES.items():
        folder = os.path.join(res_dir, "mipmap-" + name)
        os.makedirs(folder, exist_ok=True)
        path = os.path.join(folder, "ic_launcher.png")
        write_png(path, size, size, render(size))
        print("icon:", path)


if __name__ == "__main__":
    main()
