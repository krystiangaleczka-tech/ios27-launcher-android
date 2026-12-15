"""Compare two local, unframed RGB screenshots at a common width (T04)."""
import argparse
import json

import numpy as np
from PIL import Image


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("reference")
    parser.add_argument("actual")
    parser.add_argument("--anchor", choices=["top", "center", "bottom"], default="top")
    parser.add_argument("--mask", type=int, nargs=4, action="append", default=[],
                        metavar=("X", "Y", "WIDTH", "HEIGHT"), help="exclude a rectangle in reference pixels")
    args = parser.parse_args()
    with Image.open(args.reference) as a, Image.open(args.actual) as b:
        h = round(b.height * a.width / b.width)
        if h < 1:
            parser.error("invalid image ratio")
        actual = np.asarray(b.convert("RGB").resize((a.width, h), Image.Resampling.LANCZOS))
        ref = np.asarray(a.convert("RGB"))
    top = round((h - len(ref)) * {"top": 0, "center": 0.5, "bottom": 1}[args.anchor])
    lo = max(0, -top)
    hi = min(len(ref), h - top)
    mask = np.ones(ref.shape[:2], dtype=bool)
    for x, y, w, height in args.mask:
        if min(x, y) < 0 or min(w, height) <= 0:
            parser.error("invalid mask")
        mask[y:y+height, x:x+w] = False
    valid = mask[lo:hi]
    if not valid.any():
        parser.error("empty comparison area")
    diff = np.abs(actual[lo+top:hi+top][valid].astype(np.int16) - ref[lo:hi][valid])
    print(json.dumps(dict(width=ref.shape[1], anchor=args.anchor, pixels=len(diff),
                          changed=int((diff.max(axis=1) > 0).sum()), mean_abs_rgb=float(diff.mean()),
                          max_abs_rgb=int(diff.max()))))


if __name__ == "__main__":
    main()
