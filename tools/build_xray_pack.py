#!/usr/bin/env python3
"""Build a self-contained Bedrock .mcpack from the checked-in X-Ray pack sources."""
from __future__ import annotations

import json
import struct
import zlib
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "xray-pack"
OUTPUT = ROOT / "dist" / "FRUIT-CLIENT-XRAY-1.0.mcpack"


def png_rgba(width: int, height: int, pixels: bytes) -> bytes:
    def chunk(kind: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    rows = b"".join(b"\x00" + pixels[y * width * 4:(y + 1) * width * 4] for y in range(height))
    return (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", struct.pack(">2I5B", width, height, 8, 6, 0, 0, 0))
        + chunk(b"IDAT", zlib.compress(rows, 9))
        + chunk(b"IEND", b"")
    )


def solid_texture(rgb: tuple[int, int, int], seed: int) -> bytes:
    pixels = bytearray()
    for y in range(16):
        for x in range(16):
            # Bright mineral fill with a dark rim and a small contrasting crystal pattern.
            edge = x in (0, 15) or y in (0, 15)
            sparkle = ((x * 7 + y * 11 + seed) % 13) in (0, 1, 2)
            if edge:
                color = (18, 18, 22)
            elif sparkle:
                color = tuple(min(255, c + 55) for c in rgb)
            else:
                color = rgb
            pixels.extend((*color, 255))
    return png_rgba(16, 16, bytes(pixels))


def icon_png() -> bytes:
    pixels = bytearray()
    for y in range(64):
        for x in range(64):
            border = x < 4 or y < 4 or x >= 60 or y >= 60
            cross = abs(x - 32) <= 4 or abs(y - 32) <= 4
            if border:
                c = (20, 20, 24, 255)
            elif cross:
                c = (230, 45, 70, 255)
            else:
                c = (34, 34, 40, 255)
            pixels.extend(c)
    return png_rgba(64, 64, bytes(pixels))


def main() -> None:
    manifest = json.loads((SOURCE / "manifest.json").read_text(encoding="utf-8"))
    blocks = json.loads((SOURCE / "blocks.json").read_text(encoding="utf-8"))
    atlas = json.loads((SOURCE / "textures" / "terrain_texture.json").read_text(encoding="utf-8"))
    aliases = atlas["texture_data"]
    block_aliases = {v["textures"] for k, v in blocks.items() if k != "format_version"}
    missing = block_aliases - set(aliases)
    if missing:
        raise SystemExit(f"Missing terrain texture aliases: {sorted(missing)}")

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    colors = {
        "coal": (85, 85, 92), "iron": (230, 180, 125),
        "copper": (230, 115, 65), "gold": (255, 215, 35),
        "redstone": (255, 35, 45), "lapis": (45, 100, 255),
        "diamond": (30, 245, 245), "emerald": (35, 255, 95),
        "nether_gold": (255, 155, 20), "quartz": (250, 245, 225),
        "ancient_debris": (170, 90, 65),
    }

    with zipfile.ZipFile(OUTPUT, "w", compression=zipfile.ZIP_DEFLATED) as pack:
        for path in SOURCE.rglob("*"):
            if path.is_file() and path.name not in ("README.md",):
                pack.write(path, path.relative_to(SOURCE).as_posix())
        pack.writestr("textures/blocks/transparent.png", png_rgba(16, 16, bytes(16 * 16 * 4)))
        for index, (name, color) in enumerate(colors.items()):
            pack.writestr(f"textures/blocks/{name}.png", solid_texture(color, index * 17))
        pack.writestr("pack_icon.png", icon_png())

    # Re-open the archive to catch packaging errors before CI uploads it.
    with zipfile.ZipFile(OUTPUT) as pack:
        required = {"manifest.json", "blocks.json", "textures/terrain_texture.json", "pack_icon.png"}
        missing_files = required - set(pack.namelist())
        if missing_files:
            raise SystemExit(f"Pack is missing files: {sorted(missing_files)}")
        json.loads(pack.read("manifest.json"))
        json.loads(pack.read("blocks.json"))
        json.loads(pack.read("textures/terrain_texture.json"))

    print(f"Built {OUTPUT} ({OUTPUT.stat().st_size} bytes)")


if __name__ == "__main__":
    main()
