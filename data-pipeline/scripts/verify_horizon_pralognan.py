"""Verification independante du moteur d'horizon M2.

Replication exacte de HorizonComputer (Kotlin) en Python, sur le pack
terrain reel (data-pipeline/out/terrain), depuis Pralognan (45.4167, 6.7167,
1420 m) :
  1. profil d'horizon a 8 azimuts cardinaux — la Grande Casse doit dominer
     vers 105 deg (~+10 deg) ;
  2. occlusion du Mont Blanc (48 km, NNE ~14 deg) — derriere la crete ?
  3. coherence avec ce qu'un randonneur connait du site.
"""
import math
import pathlib
import struct

TILE_DEG = 2
TILE_PX = 480
TERRAIN = pathlib.Path(r"C:\Users\Lui\KEstCeQueCePic\data-pipeline\out\terrain")
EARTH_R = 6371000.0
R_EFF = EARTH_R * 7.0 / 6.0


def tile_name(sw_lat, sw_lon):
    hemi = "W" if sw_lon < 0 else "E"
    return f"t_N{sw_lat}_{hemi}{abs(sw_lon):03d}.bin"


def elevation_at(lat, lon):
    sw_lat = math.floor(lat / TILE_DEG) * TILE_DEG
    sw_lon = math.floor(lon / TILE_DEG) * TILE_DEG
    path = TERRAIN / tile_name(sw_lat, sw_lon)
    if not path.exists():
        return 0
    data = path.read_bytes()
    col = int((lon - sw_lon) / TILE_DEG * TILE_PX)
    row = int((sw_lat + TILE_DEG - lat) / TILE_DEG * TILE_PX)
    col = max(0, min(TILE_PX - 1, col))
    row = max(0, min(TILE_PX - 1, row))
    offset = (row * TILE_PX + col) * 2
    return struct.unpack_from("<H", data, offset)[0]


def horizon_at(obs_lat, obs_lon, obs_alt, az_deg, d_max=300_000.0):
    az = math.radians(az_deg)
    lat = math.radians(obs_lat)
    best = -0.15
    d = 400.0
    while d <= d_max:
        delta = d / EARTH_R
        sin_lat2 = math.sin(lat) * math.cos(delta) + math.cos(lat) * math.sin(delta) * math.cos(az)
        lat2 = math.asin(sin_lat2)
        lon2 = obs_lon + math.degrees(
            math.atan2(math.sin(az) * math.sin(delta) * math.cos(lat),
                       math.cos(delta) - math.sin(lat) * sin_lat2)
        )
        h = elevation_at(math.degrees(lat2), lon2)
        drop = d * d / (2.0 * R_EFF)
        angle = math.atan2(h - obs_alt - drop, d)
        if angle > best:
            best = angle
        d *= 1.035
    return math.degrees(best)


OBS = (45.4167, 6.7167, 1420.0)

print("=== Profil d'horizon depuis Pralognan-la-Vanoise (degres) ===")
for az in [0, 45, 90, 105, 135, 180, 225, 270, 315]:
    print(f"  azimut {az:3d} deg : horizon a {horizon_at(*OBS, az):+.2f} deg")

print()
print("=== Sommets de reference ===")
# Grande Casse 45.3881, 6.8728, 3855 m — ~13 km ESE (~105 deg)
for name, lat, lon, ele in [
    ("Grande Casse", 45.3881, 6.8728, 3855),
    ("Grande Motte", 45.4760, 6.5760, 3656),
    ("Mont Blanc", 45.8336, 6.8647, 4808),
    ("Aiguille de la Vanoise", 45.3700, 6.8400, 2796),
]:
    # distance/azimut approches (equirectangulaire)
    dx = (lon - OBS[1]) * 111.32 * math.cos(math.radians(OBS[0]))
    dy = (lat - OBS[0]) * 111.32
    dist = math.hypot(dx, dy) * 1000
    az = math.degrees(math.atan2(dx, dy)) % 360
    elev = math.degrees(math.atan2(ele - OBS[2], dist))
    hor = horizon_at(*OBS, az)
    occluded = elev < hor - 0.12
    print(
        f"  {name:22s} az {az:5.1f}  dist {dist/1000:5.1f} km  "
        f"elevation {elev:+5.2f}  horizon {hor:+5.2f}  "
        f"{'OCCLUS' if occluded else 'visible'}"
    )
