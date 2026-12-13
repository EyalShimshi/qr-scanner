#!/usr/bin/env python3
"""Reads the codes CreatedCodesTest drew (app/build/created-codes) with zxing-cpp, the reader QR
Scanner scans with, and checks that each holds what was encoded, the way the app's own check does
(ScanEngine.readBack, CodeImage.matches). Exits with 1 when any doesn't."""

import json
import os
import re
import sys
from pathlib import Path

import zxingcpp
from PIL import Image


def format_name(barcode_format) -> str:
    """zxing-cpp's name for a format ("Micro QR Code") as the manifest lists them ("microqrcode")."""
    return re.sub(r"[^a-z0-9]", "", str(barcode_format).lower())


def strip_guards(text: str) -> str:
    return text.upper().strip("ABCDTN*E")


def matches(fmt: str, payload: str, read: str) -> bool:
    """CodeImage.matches: EAN/UPC may gain their check digit, Codabar may drop its start and stop letters."""
    if read == payload:
        return True
    if fmt == "CODABAR":
        return strip_guards(read) == strip_guards(payload)
    if fmt in ("EAN_13", "EAN_8", "UPC_A", "UPC_E"):
        return read.lstrip("0") == payload.lstrip("0") or (len(read) == len(payload) + 1 and read.startswith(payload))
    return False


def main() -> int:
    folder = Path(sys.argv[1] if len(sys.argv) > 1 else "app/build/created-codes")
    samples = json.loads((folder / "manifest.json").read_text(encoding="utf-8"))
    rows = []
    failed = 0
    for sample in samples:
        image = Image.open(folder / sample["file"]).convert("L")
        # As ScanEngine.readBack: first as a perfect image, then the way photos are read.
        found = zxingcpp.read_barcodes(image, is_pure=True) or zxingcpp.read_barcodes(image)
        reads = [(barcode.text, str(barcode.format)) for barcode in found]
        ok = any(matches(sample["format"], sample["text"], text) and format_name(fmt) in sample["formats"] for text, fmt in reads)
        failed += 0 if ok else 1
        shown = "; ".join(f"{fmt}: {text!r}" for text, fmt in reads) or "nothing"
        print(f"{'ok  ' if ok else 'FAIL'} {sample['file']}: {sample['text']!r} -> {shown}")
        rows.append(f"| {'✅' if ok else '❌'} | {sample['file']} | `{sample['text']}` | {shown.replace('|', '/')} |")

    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as out:
            out.write(f"## Created codes read back with zxing-cpp {zxingcpp.__version__ if hasattr(zxingcpp, '__version__') else ''}\n\n")
            out.write("| | Image | Encoded | Read |\n|---|---|---|---|\n")
            out.write("\n".join(rows) + "\n")
    if failed:
        print(f"::error::{failed} of {len(samples)} created codes didn't read back as encoded (see the created-codes artifact).")
        return 1
    print(f"All {len(samples)} created codes read back as encoded.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
