#!/usr/bin/env python3
"""Natural Earth 국가 경계를 서버가 읽는 압축 파일로 변환한다.

입력 파일을 내려받는 방법과 보정 근거는 docs/country-boundaries.md에 있다.
같은 입력이면 항상 같은 바이트를 만든다.
"""

import argparse
import gzip
import hashlib
import io
import json
import re
import struct
from pathlib import Path

SOURCE_SHA256 = "57da82be755f4afccd8f3b14251bb2752f5df1395f47d2d86f817470c4a48862"
MAGIC = b"QCB1"
SCALE = 1_000_000
# UNDOF 구역에 붙은 Natural Earth 자체 코드다. ISO 3166-1 국가가 아니다.
EXCLUDED_CODES = {"XD"}
# 크림반도는 국가를 판별하지 않는다(#452 D3). 이 점을 포함하는 RU 다각형 하나를 뺀다.
CRIMEA_POINT = (34.1024, 44.9521)
# 원본에 독도가 없어 두 섬을 감싸는 영역을 더한다(#452 D2).
DOKDO = [(131.855, 37.233), (131.878, 37.233), (131.878, 37.248), (131.855, 37.248), (131.855, 37.233)]


def contains(ring, x, y):
    inside = False
    for (x1, y1), (x2, y2) in zip(ring, ring[1:]):
        if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1:
            inside = not inside
    return inside


def quantize(ring):
    points = []
    for x, y in (point[:2] for point in ring):
        point = (round(x * SCALE), round(y * SCALE))
        if not points or points[-1] != point:
            points.append(point)
    if points[0] != points[-1]:
        raise SystemExit("닫히지 않은 경계가 있다")
    return points


def polygons(features):
    removed = 0
    for feature in features:
        code = feature["properties"]["ISO_A2_EH"]
        if not re.fullmatch(r"[A-Z]{2}", code) or code in EXCLUDED_CODES:
            continue
        geometry = feature["geometry"]
        parts = geometry["coordinates"] if geometry["type"] == "MultiPolygon" else [geometry["coordinates"]]
        for rings in parts:
            if code == "RU" and contains([p[:2] for p in rings[0]], *CRIMEA_POINT):
                removed += 1
                continue
            yield code, rings
    if removed != 1:
        raise SystemExit(f"크림반도 다각형이 1개가 아니라 {removed}개다")
    yield "KR", [DOKDO]


def encode(features):
    out = io.BytesIO()
    items = []
    for code, rings in polygons(features):
        kept = [quantize(ring) for ring in rings]
        if len(kept[0]) < 4:
            continue
        items.append((code, [ring for ring in kept if len(ring) >= 4]))
    items.sort(key=lambda item: item[0])
    out.write(MAGIC + struct.pack(">i", len(items)))
    for code, rings in items:
        out.write(code.encode("ascii") + struct.pack(">i", len(rings)))
        for ring in rings:
            out.write(struct.pack(">i", len(ring)))
            previous = (0, 0)
            for point in ring:
                out.write(struct.pack(">ii", point[0] - previous[0], point[1] - previous[1]))
                previous = point
    return out.getvalue(), items


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    raw = args.source.read_bytes()
    if hashlib.sha256(raw).hexdigest() != SOURCE_SHA256:
        raise SystemExit("원본의 SHA-256이 다르다")
    payload, items = encode(json.loads(raw)["features"])
    compressed = gzip.compress(payload, compresslevel=9, mtime=0)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_bytes(compressed)
    print(f"polygons={len(items)} countries={len({code for code, _ in items})}"
          f" points={sum(len(r) for _, rings in items for r in rings)} bytes={len(compressed)}"
          f" sha256={hashlib.sha256(compressed).hexdigest()}")


if __name__ == "__main__":
    main()
