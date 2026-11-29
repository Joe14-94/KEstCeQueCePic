"""Validation des ameliorations du profil d'horizon (v0.5.1).

Compare, depuis Pralognan simule, le profil actuel (voisin le plus proche,
brut) avec le profil ameliore (interpolation bilineaire du DEM + lissage
moyenne glissante 5 bacs + hauteur de l'oeil 1,6 m).
"""
import math
import pathlib
import struct

TILE_DEG = 2
TILE_PX = 480
TERRAIN = pathlib.Path(r"C:\Users\Lui\KEstCeQueCePic\data-pipeline\out\terrain")
EARTH_R = 6371000.0
R_EFF = EARTH_R * 7.0 / 6.0
EYE_H = 1.6

_cache = {}


def tile(sw_lat, sw_lon):
    hemi = "W" if sw_lon < 0 else "E"
    name = f"t_N{sw_lat}_{hemi}{abs(sw_lon):03d}.bin"
    if name not in _cache:
        path = TERRAIN / name
        _cache[name] = path.read_bytes() if path.exists() else None
    return _cache[name]


def elev_nn(lat, lon):
    """Voisin le plus proche (comportement actuel)."""
    sw_lat = math.floor(lat / TILE_DEG) * TILE_DEG
    sw_lon = math.floor(lon / TILE_DEG) * TILE_DEG
    data = tile(sw_lat, sw_lon)
    if data is None:
        return 0.0
    col = max(0, min(TILE_PX - 1, int((lon - sw_lon) / TILE_DEG * TILE_PX)))
    row = max(0, min(TILE_PX - 1, int((sw_lat + TILE_DEG - lat) / TILE_DEG * TILE_PX)))
    return struct.unpack_from("<H", data, (row * TILE_PX + col) * 2)[0]


def elev_bilinear(lat, lon):
    """Interpolation bilineaire dans le pixel du DEM."""
    sw_lat = math.floor(lat / TILE_DEG) * TILE_DEG
    sw_lon = math.floor(lon / TILE_DEG) * TILE_DEG
    data = tile(sw_lat, sw_lon)
    if data is None:
        return 0.0
    fx = (lon - sw_lon) / TILE_DEG * TILE_PX - 0.5
    fy = (sw_lat + TILE_DEG - lat) / TILE_DEG * TILE_PX - 0.5
    x0 = int(math.floor(fx))
    y0 = int(math.floor(fy))
    tx = fx - x0
    ty = fy - y0
    vals = []
    for dy in (0, 1):
        for dx in (0, 1):
            c = max(0, min(TILE_PX - 1, x0 + dx))
            r = max(0, min(TILE_PX - 1, y0 + dy))
            vals.append(struct.unpack_from("<H", data, (r * TILE_PX + c) * 2)[0])
    h00, h10, h01, h11 = vals
    return (h00 * (1 - tx) * (1 - ty) + h10 * tx * (1 - ty) +
            h01 * (1 - tx) * ty + h11 * tx * ty)


def horizon_profile(obs_lat, obs_lon, obs_alt, sampler, d_start=900.0, smooth=0):
    out = []
    for i in range(720):
        az = math.radians(i * 0.5)
        lat = math.radians(obs_lat)
        best = -0.15
        d = d_start
        while d <= 300_000.0:
            delta = d / EARTH_R
            sin_lat2 = math.sin(lat) * math.cos(delta) + math.cos(lat) * math.sin(delta) * math.cos(az)
            lat2 = math.asin(sin_lat2)
            lon2 = obs_lon + math.degrees(
                math.atan2(math.sin(az) * math.sin(delta) * math.cos(lat),
                           math.cos(delta) - math.sin(lat) * sin_lat2))
            h = sampler(math.degrees(lat2), lon2)
            drop = d * d / (2.0 * R_EFF)
            angle = math.atan2(h - obs_alt - drop, d)
            if angle > best:
                best = angle
            d *= 1.035
        out.append(math.degrees(best))
    if smooth:
        out = [sum(out[(i + k) % 720] for k in range(-smooth, smooth + 1)) / (2 * smooth + 1)
               for i in range(720)]
    return out


OBS = (45.4167, 6.7167, 1420.0 + EYE_H)

print("az   |  actuel (NN, brut)  |  ameliore (bilineaire + lisse 5 + oeil 1,6m)")
p_nn = horizon_profile(*OBS, elev_nn)
p_bl = horizon_profile(*OBS, elev_bilinear, smooth=2)
for az in range(0, 360, 30):
    i = int(az / 0.5)
    print(f"{az:3d}  |  {p_nn[i]:+7.2f} deg      |  {p_bl[i]:+7.2f} deg")

# Ecart-type local (mesure de "dents de scie") : derivee seconde
nn_rough = sum(abs(p_nn[(i + 1) % 720] - p_nn[i]) for i in range(720)) / 720
bl_rough = sum(abs(p_bl[(i + 1) % 720] - p_bl[i]) for i in range(720)) / 720
print(f"\nRugosite moyenne du profil (variation moyenne entre bacs de 0,5 deg) :")
print(f"  actuel   : {nn_rough:.3f} deg/bac")
print(f"  ameliore : {bl_rough:.3f} deg/bac")
