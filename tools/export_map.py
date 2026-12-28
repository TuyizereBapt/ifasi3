"""Export the Kigali GeoPackage to the offline Android asset.

Run with Python 3.9+ and a native PROJ library. Reads only the section, group
and road layers. Coordinates are WGS84, longitude before latitude.
"""
import argparse
import ctypes as c
from ctypes.util import find_library
from pathlib import Path
import math
import sqlite3
import struct


def make_projection():
    proj = c.CDLL(find_library("proj") or "/opt/homebrew/opt/proj/lib/libproj.dylib")
    proj.proj_create.argtypes = [c.c_void_p, c.c_char_p]
    proj.proj_create.restype = c.c_void_p
    projection = proj.proj_create(None, b"+proj=utm +zone=35 +south +datum=WGS84 +units=m")
    if not projection:
        raise RuntimeError("Cannot initialize EPSG:32735")
    proj.proj_trans_generic.argtypes = [c.c_void_p, c.c_int] + [
        c.POINTER(c.c_double), c.c_size_t, c.c_size_t
    ] * 4
    proj.proj_trans_generic.restype = c.c_size_t

    def encode(points):
        n = len(points)
        x, y = [(c.c_double * n)(*axis) for axis in zip(*points)]
        count = proj.proj_trans_generic(projection, -1, x, 8, n, y, 8, n,
                                        None, 0, 0, None, 0, 0)
        if n != count:
            raise ValueError("Coordinate transform failed")
        return " ".join(f"{math.degrees(a):.7f},{math.degrees(b):.7f}" for a,b in zip(x,y))

    return encode


def decode(blob, polygon=True):
    # Restrict input to this project's 2D GeoPackage schema.
    if blob[:2] != b"GP" or struct.unpack_from("<i", blob, 4)[0] != 32735:
        raise ValueError("Expected EPSG:32735 GeoPackage geometry")
    offset = 8 + [0,32,48,48,64][(blob[3] >> 1) & 7]
    wkb = blob[offset:]
    if wkb[0] != 1 or struct.unpack_from("<I", wkb, 1)[0] != (3 if polygon else 2):
        raise ValueError("Expected a little-endian 2D Polygon or LineString")
    if polygon and struct.unpack_from("<I", wkb, 5)[0] != 1:
        raise ValueError("Polygon holes need separate rendering")
    start = 9 if polygon else 5
    n = struct.unpack_from("<I", wkb, start)[0]
    points = list(struct.iter_unpack("<dd", wkb[start+4:]))
    if len(points) != n or n < (4 if polygon else 2):
        raise ValueError("Invalid point count")
    return points


def label_point(ring):
    """Choose a point well inside the polygon even for curved or concave sections."""
    edges = list(zip(ring, ring[1:]))
    def clearance(x, y):
        result = float("inf")
        for (ax, ay), (bx, by) in edges:
            dx, dy = bx-ax, by-ay
            t = max(0, min(1, ((x-ax)*dx + (y-ay)*dy) / (dx*dx+dy*dy or 1)))
            result = min(result, (x-ax-t*dx)**2 + (y-ay-t*dy)**2)
        return result
    ys = [y for _,y in ring]
    candidates = []
    for step in range(1, 40):
        y = min(ys) + step*(max(ys)-min(ys))/40
        cuts = sorted(ax+(bx-ax)*(y-ay)/(by-ay)
                      for (ax,ay),(bx,by) in edges if (ay>y) != (by>y))
        for left,right in zip(cuts[::2], cuts[1::2]):
            candidates.extend((left + (right-left)*n/8, y) for n in range(1,8))
    return max(candidates, key=lambda p: clearance(*p))


def export(db):
    transform = make_projection()
    rows = []
    zones = {}
    for group,name,blob in db.execute("SELECT group_no,group_name,geometry FROM group_zones ORDER BY group_no"):
        points = decode(blob)
        zones[group] = points
        rows.append(("Z",group,name,transform([label_point(points)]),transform(points)))
    sections = list(db.execute("SELECT area_no,group_no,geometry FROM assignments ORDER BY area_no"))
    if set(zones) != set(range(1,8)) or [s[0] for s in sections] != list(range(1,147)):
        raise ValueError("Review changes to zone or section identity before replacing this edition")
    for number,group,blob in sections:
        if group not in zones:
            raise ValueError("Unknown group")
        points = decode(blob)
        rows.append(("T",number,group,transform([label_point(points)]),transform(points)))
    xs,ys = zip(*(p for zone in zones.values() for p in zone))
    left,right,bottom,top = min(xs)-450,max(xs)+450,min(ys)-450,max(ys)+450
    for road,kind,name,blob in db.execute("SELECT fid,highway,name,geom FROM roads ORDER BY fid"):
        line = decode(blob, False)
        rx,ry = zip(*line)
        if max(rx)<left or min(rx)>right or max(ry)<bottom or min(ry)>top:
            continue
        rows.append(("R",road,kind," ".join((name or "").split()),transform(line)))
    return "\n".join("\t".join(map(str,row)) for row in rows) + "\n"


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("geopackage", type=Path)
    args = parser.parse_args()
    destination = Path(__file__).resolve().parents[1]/"app/src/main/assets/kigali.tsv"
    with sqlite3.connect(args.geopackage.resolve().as_uri()+"?mode=ro", uri=True) as db:
        db.execute("BEGIN")
        data = export(db)
    destination.parent.mkdir(exist_ok=True, parents=True)
    destination.write_text(data, encoding="utf-8")
    print(f"Exported {data.count(chr(10))} features into {destination.name}")
