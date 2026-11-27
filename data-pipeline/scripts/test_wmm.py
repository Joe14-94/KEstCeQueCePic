"""Validation de mon implementation WMM2025 contre pygeomag (reference).

Mon implementation suit les equations du rapport WMM (harmoniques
spheriques d'ordre 12, Schmidt semi-normalisees, rotation geocentrique ->
geodesique). Si elle coincide avec pygeomag a < 0,01 degre, elle est
portee telle quelle en Kotlin pour l'app (100 % hors-ligne).
"""
import datetime
import math

from pygeomag import GeoMag

A_WGS = 6378.137
F_WGS = 1 / 298.257223563
E2 = F_WGS * (2 - F_WGS)
A_MAG = 6371.2
EPOCH = 2025.0
N_MAX = 12

# WMM2025.COF (NOAA/NCEI, domaine public) : n, m, g, h, dg, dh
COF = [
    (1, 0, -29351.8, 0.0, 12.0, 0.0), (1, 1, -1410.8, 4545.4, 9.7, -21.5),
    (2, 0, -2556.6, 0.0, -11.6, 0.0), (2, 1, 2951.1, -3133.6, -5.2, -27.7),
    (2, 2, 1649.3, -815.1, -8.0, -12.1), (3, 0, 1361.0, 0.0, -1.3, 0.0),
    (3, 1, -2404.1, -56.6, -4.2, 4.0), (3, 2, 1243.8, 237.5, 0.4, -0.3),
    (3, 3, 453.6, -549.5, -15.6, -4.1), (4, 0, 895.0, 0.0, -1.6, 0.0),
    (4, 1, 799.5, 278.6, -2.4, -1.1), (4, 2, 55.7, -133.9, -6.0, 4.1),
    (4, 3, -281.1, 212.0, 5.6, 1.6), (4, 4, 12.1, -375.6, -7.0, -4.4),
    (5, 0, -233.2, 0.0, 0.6, 0.0), (5, 1, 368.9, 45.4, 1.4, -0.5),
    (5, 2, 187.2, 220.2, 0.0, 2.2), (5, 3, -138.7, -122.9, 0.6, 0.4),
    (5, 4, -142.0, 43.0, 2.2, 1.7), (5, 5, 20.9, 106.1, 0.9, 1.9),
    (6, 0, 64.4, 0.0, -0.2, 0.0), (6, 1, 63.8, -18.4, -0.4, 0.3),
    (6, 2, 76.9, 16.8, 0.9, -1.6), (6, 3, -115.7, 48.8, 1.2, -0.4),
    (6, 4, -40.9, -59.8, -0.9, 0.9), (6, 5, 14.9, 10.9, 0.3, 0.7),
    (6, 6, -60.7, 72.7, 0.9, 0.9), (7, 0, 79.5, 0.0, -0.0, 0.0),
    (7, 1, -77.0, -48.9, -0.1, 0.6), (7, 2, -8.8, -14.4, -0.1, 0.5),
    (7, 3, 59.3, -1.0, 0.5, -0.8), (7, 4, 15.8, 23.4, -0.1, 0.0),
    (7, 5, 2.5, -7.4, -0.8, -1.0), (7, 6, -11.1, -25.1, -0.8, 0.6),
    (7, 7, 14.2, -2.3, 0.8, -0.2), (8, 0, 23.2, 0.0, -0.1, 0.0),
    (8, 1, 10.8, 7.1, 0.2, -0.2), (8, 2, -17.5, -12.6, 0.0, 0.5),
    (8, 3, 2.0, 11.4, 0.5, -0.4), (8, 4, -21.7, -9.7, -0.1, 0.4),
    (8, 5, 16.9, 12.7, 0.3, -0.5), (8, 6, 15.0, 0.7, 0.2, -0.6),
    (8, 7, -16.8, -5.2, -0.0, 0.3), (8, 8, 0.9, 3.9, 0.2, 0.2),
    (9, 0, 4.6, 0.0, -0.0, 0.0), (9, 1, 7.8, -24.8, -0.1, -0.3),
    (9, 2, 3.0, 12.2, 0.1, 0.3), (9, 3, -0.2, 8.3, 0.3, -0.3),
    (9, 4, -2.5, -3.3, -0.3, 0.3), (9, 5, -13.1, -5.2, 0.0, 0.2),
    (9, 6, 2.4, 7.2, 0.3, -0.1), (9, 7, 8.6, -0.6, -0.1, -0.2),
    (9, 8, -8.7, 0.8, 0.1, 0.4), (9, 9, -12.9, 10.0, -0.1, 0.1),
    (10, 0, -1.3, 0.0, 0.1, 0.0), (10, 1, -6.4, 3.3, 0.0, 0.0),
    (10, 2, 0.2, 0.0, 0.1, -0.0), (10, 3, 2.0, 2.4, 0.1, -0.2),
    (10, 4, -1.0, 5.3, -0.0, 0.1), (10, 5, -0.6, -9.1, -0.3, -0.1),
    (10, 6, -0.9, 0.4, 0.0, 0.1), (10, 7, 1.5, -4.2, -0.1, 0.0),
    (10, 8, 0.9, -3.8, -0.1, -0.1), (10, 9, -2.7, 0.9, -0.0, 0.2),
    (10, 10, -3.9, -9.1, -0.0, -0.0), (11, 0, 2.9, 0.0, 0.0, 0.0),
    (11, 1, -1.5, 0.0, -0.0, -0.0), (11, 2, -2.5, 2.9, 0.0, 0.1),
    (11, 3, 2.4, -0.6, 0.0, -0.0), (11, 4, -0.6, 0.2, 0.0, 0.1),
    (11, 5, -0.1, 0.5, -0.1, -0.0), (11, 6, -0.6, -0.3, 0.0, -0.0),
    (11, 7, -0.1, -1.2, -0.0, 0.1), (11, 8, 1.1, -1.7, -0.1, -0.0),
    (11, 9, -1.0, -2.9, -0.1, 0.0), (11, 10, -0.2, -1.8, -0.1, 0.0),
    (11, 11, 2.6, -2.3, -0.1, 0.0), (12, 0, -2.0, 0.0, 0.0, 0.0),
    (12, 1, -0.2, -1.3, 0.0, -0.0), (12, 2, 0.3, 0.7, -0.0, 0.0),
    (12, 3, 1.2, 1.0, -0.0, -0.1), (12, 4, -1.3, -1.4, -0.0, 0.1),
    (12, 5, 0.6, -0.0, -0.0, -0.0), (12, 6, 0.6, 0.6, 0.1, -0.0),
    (12, 7, 0.5, -0.1, -0.0, -0.0), (12, 8, -0.1, 0.8, 0.0, 0.0),
    (12, 9, -0.4, 0.1, 0.0, -0.0), (12, 10, -0.2, -1.0, -0.1, -0.0),
    (12, 11, -1.3, 0.1, -0.0, 0.0), (12, 12, -0.7, 0.2, -0.1, -0.1),
]


def geodetic_to_spherical(lat_deg, lon_deg, alt_km):
    """(latitude geodesique, altitude) -> (latitude geocentrique, rayon)."""
    phi = math.radians(lat_deg)
    lam = math.radians(lon_deg)
    s = math.sin(phi)
    n = A_WGS / math.sqrt(1.0 - E2 * s * s)
    x = (n + alt_km) * math.cos(phi) * math.cos(lam)
    y = (n + alt_km) * math.cos(phi) * math.sin(lam)
    z = (n * (1.0 - E2) + alt_km) * s
    r = math.sqrt(x * x + y * y + z * z)
    phi_c = math.asin(z / r)
    return phi_c, r


def declination_deg(lat_deg, lon_deg, alt_m, year_decimal):
    phi_c, r = geodetic_to_spherical(lat_deg, lon_deg, alt_m / 1000.0)
    phi = math.radians(lat_deg)
    lam = math.radians(lon_deg)
    dt = year_decimal - EPOCH

    s = math.sin(phi_c)
    c = max(math.cos(phi_c), 1e-12)

    # Legendre Schmidt semi-normalisees + derivees / phi'
    # Base : S(1,0) = sin, S(1,1) = cos ; recursion Chapman-Bartels.
    P = [[0.0] * 13 for _ in range(13)]
    dP = [[0.0] * 13 for _ in range(13)]
    P[0][0] = 1.0
    P[1][0] = s
    P[1][1] = c
    dP[0][0] = 0.0
    dP[1][0] = c
    dP[1][1] = -s
    for n in range(2, N_MAX + 1):
        k = math.sqrt((2 * n - 1) / (2 * n))
        P[n][n] = k * c * P[n - 1][n - 1]
        dP[n][n] = k * (c * dP[n - 1][n - 1] - s * P[n - 1][n - 1])
        for m in range(0, n):
            knm = math.sqrt(n * n - m * m)
            knm1 = math.sqrt((n - 1) * (n - 1) - m * m)
            P[n][m] = ((2 * n - 1) * s * P[n - 1][m] - knm1 * P[n - 2][m]) / knm
            dP[n][m] = (
                (2 * n - 1) * (c * P[n - 1][m] + s * dP[n - 1][m]) - knm1 * dP[n - 2][m]
            ) / knm

    ar = A_MAG / r
    bx = 0.0  # nord (geocentrique)
    by = 0.0  # est
    bz = 0.0  # bas (vers le centre)
    for n, m, g, h, dg, dh in COF:
        gct = g + dt * dg
        hct = h + dt * dh
        arn = ar ** (n + 2)
        cm = math.cos(m * lam)
        sm = math.sin(m * lam)
        bz += arn * (n + 1) * (gct * cm + hct * sm) * P[n][m]
        bx -= arn * (gct * cm + hct * sm) * dP[n][m]
        by += arn * m * (gct * sm - hct * cm) * P[n][m] / c

    # Rotation geocentrique -> geodesique
    psi = phi - phi_c
    x = bx * math.cos(psi) - bz * math.sin(psi)
    return math.degrees(math.atan2(by, x))


def main():
    tests = [
        ("Chamonix", 45.9231, 6.8702, 1035),
        ("Paris", 48.8566, 2.3522, 35),
        ("Oslo", 59.9139, 10.7522, 20),
        ("Tenerife", 28.2722, -16.6425, 2000),
        ("Reykjavik", 64.1466, -21.9426, 60),
        ("Nice", 43.7102, 7.2620, 15),
    ]
    date = 2026.9  # annee decimale (pygeomag attend un flottant)
    gm = GeoMag()
    print(f"{'Lieu':<12} {'pygeomag':>10} {'mien':>10} {'ecart':>8}")
    ok = True
    for name, lat, lon, alt in tests:
        ref = gm.calculate(lat, lon, alt / 1000.0, date).dec
        mine = declination_deg(lat, lon, alt, 2026.9)
        diff = abs(ref - mine)
        print(f"{name:<12} {ref:>10.3f} {mine:>10.3f} {diff:>8.3f}")
        if diff > 0.01:
            ok = False
    print("VALIDE" if ok else "ECHEC DE VALIDATION")


if __name__ == "__main__":
    main()
