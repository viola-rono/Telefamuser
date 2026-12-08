#!/usr/bin/env python3
"""
Isolated Telefam Media Sanitizer Worker.
Runs inside an isolated subprocess invoked by Erlang with resource limits & timeouts:
- Validates file byte limit (<= 10 MB)
- Decodes image using strict PIL pixel limits (blocks decompression bombs)
- Verifies format matches allowed raster formats (JPEG, PNG, WEBP)
- Normalizes EXIF orientation ONLY in memory, strips ALL EXIF/XMP/IPTC/ICC metadata
- Re-encodes compressed clean JPEG inside target bounding dimensions
- Emits deterministic SHA-256 fingerprint of sanitized output
"""
import hashlib
import io
import json
import os
import resource
import sys

MAX_INPUT_BYTES = 10 * 1024 * 1024
MAX_PIXELS = 40_000_000


def apply_isolation_limits() -> None:
    try:
        resource.setrlimit(resource.RLIMIT_CPU, (7, 7))
        # Cap address space at 512 MB to prevent decompression bomb OOM
        mem_cap = 512 * 1024 * 1024
        resource.setrlimit(resource.RLIMIT_AS, (mem_cap, mem_cap))
    except Exception:
        pass


def main() -> int:
    apply_isolation_limits()
    if len(sys.argv) != 5:
        print(json.dumps({"ok": False, "error": "invalid_args"}))
        return 2

    input_path = sys.argv[1]
    output_path = sys.argv[2]
    kind = sys.argv[3]
    declared_ext = sys.argv[4].lower().lstrip(".")

    try:
        from PIL import Image, ImageOps
    except ImportError:
        print(json.dumps({"ok": False, "error": "imaging_backend_unavailable"}))
        return 3

    Image.MAX_IMAGE_PIXELS = MAX_PIXELS

    if not os.path.isfile(input_path):
        print(json.dumps({"ok": False, "error": "missing_input"}))
        return 4

    size = os.path.getsize(input_path)
    if size <= 12 or size > MAX_INPUT_BYTES:
        print(json.dumps({"ok": False, "error": "size_limit_exceeded"}))
        return 5

    try:
        with open(input_path, "rb") as fh:
            raw = fh.read(MAX_INPUT_BYTES + 1)
        if len(raw) > MAX_INPUT_BYTES:
            print(json.dumps({"ok": False, "error": "size_limit_exceeded"}))
            return 5

        img = Image.open(io.BytesIO(raw))
        fmt = (img.format or "").upper()
        if fmt not in ("JPEG", "PNG", "WEBP"):
            print(json.dumps({"ok": False, "error": "unsupported_format"}))
            return 6

        if declared_ext:
            valid_match = (
                (fmt == "JPEG" and declared_ext in ("jpg", "jpeg"))
                or (fmt == "PNG" and declared_ext == "png")
                or (fmt == "WEBP" and declared_ext == "webp")
            )
            if not valid_match:
                print(json.dumps({"ok": False, "error": "extension_mismatch"}))
                return 7

        img.load()
        img = ImageOps.exif_transpose(img)

        # Strip alpha cleanly over neutral background if RGBA/P/LA, then strip all metadata
        if img.mode in ("RGBA", "LA") or (img.mode == "P" and "transparency" in img.info):
            bg = Image.new("RGB", img.size, (16, 16, 20))
            rgba = img.convert("RGBA")
            bg.paste(rgba, mask=rgba.split()[3])
            clean_img = bg
        else:
            clean_img = img.convert("RGB")

        # Copy pure pixel buffer into a brand new Image to strip every EXIF/XMP/ICC/comment chunk
        stripped = Image.new("RGB", clean_img.size)
        stripped.putdata(list(clean_img.getdata()))

        max_dim = (1024, 1024) if kind == "avatar" else (1920, 1080)
        stripped.thumbnail(max_dim, Image.Resampling.LANCZOS)

        out_buf = io.BytesIO()
        stripped.save(out_buf, format="JPEG", quality=85, optimize=True, progressive=True)
        out_bytes = out_buf.getvalue()

        if len(out_bytes) > MAX_INPUT_BYTES:
            out_buf = io.BytesIO()
            stripped.save(out_buf, format="JPEG", quality=72, optimize=True)
            out_bytes = out_buf.getvalue()

        fingerprint = hashlib.sha256(out_bytes).hexdigest()

        with open(output_path, "wb") as out_fh:
            out_fh.write(out_bytes)

        w, h = stripped.size
        print(json.dumps({
            "ok": True,
            "mime": "image/jpeg",
            "ext": "jpg",
            "byte_size": len(out_bytes),
            "width": w,
            "height": h,
            "fingerprint_sha256": fingerprint,
        }))
        return 0
    except Exception:
        print(json.dumps({"ok": False, "error": "malicious_or_corrupt_image"}))
        return 8


if __name__ == "__main__":
    sys.exit(main())
