package fr.kestcequecepic.data

import fr.kestcequecepic.core.FarPoints

/**
 * Jeu de secours : une soixantaine de repères emblématiques, coordonnées
 * approchées (~100-500 m). Sert seulement si la base européenne ne s'ouvre pas
 * (stockage plein, par exemple) — la vue caméra le signale.
 */
object DemoPeaksSource : PeakSource {

    override fun peaksNear(latDeg: Double, lonDeg: Double, radiusKm: Double): List<Peak> =
        DEMO.filter { withinRadius(it, latDeg, lonDeg, radiusKm) }

    override fun farPoints(latDeg: Double, lonDeg: Double, radiusKm: Double): FarPoints {
        val far = DEMO.filter { withinRadius(it, latDeg, lonDeg, radiusKm) && it.eleM > 0 }
        return FarPoints(
            far.map { it.id }.toLongArray(),
            far.map { it.latDeg }.toDoubleArray(),
            far.map { it.lonDeg }.toDoubleArray(),
            far.map { it.eleM }.toIntArray(),
        )
    }

    override fun peaksByIds(ids: LongArray): List<Peak> = DEMO.filter { it.id in ids }

    override fun searchByName(tokens: List<String>, limit: Int): List<Peak> {
        if (tokens.sumOf { it.length } < 2) return emptyList()
        return DEMO
            .filter { p -> normalizeName(p.name).let { n -> tokens.all { it in n } } }
            .sortedByDescending { it.eleM }
            .take(limit)
    }

    private fun withinRadius(p: Peak, lat: Double, lon: Double, radiusKm: Double): Boolean {
        // Distance equirectangulaire, suffisante pour un prefiltre de rayon.
        val dx = (p.lonDeg - lon) * 111.32 * Math.cos(Math.toRadians(lat))
        val dy = (p.latDeg - lat) * 111.32
        return dx * dx + dy * dy <= radiusKm * radiusKm
    }

    private fun peak(
        id: Long,
        name: String,
        lat: Double,
        lon: Double,
        ele: Int,
        nameFr: String? = null,
        kind: PeakKind = PeakKind.PEAK,
    ) = Peak(id, name, lat, lon, ele, nameFr, kind)

    val DEMO: List<Peak> = listOf(
        // Alpes
        peak(1, "Mont Blanc", 45.8336, 6.8647, 4808),
        peak(2, "Aiguille du Midi", 45.8756, 6.8933, 3842),
        peak(3, "Aiguille Verte", 45.9167, 6.9333, 4122),
        peak(4, "Dôme du Goûter", 45.8528, 6.8303, 4304),
        peak(5, "Grand Combin", 45.9619, 7.2861, 4314),
        peak(6, "Matterhorn", 45.9763, 7.6583, 4478, "Cervin"),
        peak(7, "Dent Blanche", 46.0089, 7.5897, 4357),
        peak(8, "Zinalrothorn", 46.0439, 7.4856, 4221),
        peak(9, "Weisshorn", 46.0744, 7.4664, 4505),
        peak(10, "Dom", 46.1072, 7.4803, 4545),
        peak(11, "Dufourspitze (Monte Rosa)", 45.9375, 7.8678, 4634),
        peak(12, "Lyskamm", 45.9192, 7.9172, 4527),
        peak(13, "Breithorn", 45.9919, 7.8669, 4164),
        peak(14, "Eiger", 46.5864, 8.0053, 3967),
        peak(15, "Mönch", 46.5567, 7.9928, 4107),
        peak(16, "Jungfrau", 46.5376, 8.0053, 4158),
        peak(17, "Finsteraarhorn", 46.5361, 8.0256, 4274),
        peak(18, "Schreckhorn", 46.6042, 8.0261, 4078),
        peak(19, "Zugspitze", 49.0952, 11.4392, 2962),
        peak(20, "Watzmann", 47.5547, 12.9275, 2713),
        peak(21, "Großglockner", 47.1344, 12.6944, 3798),
        peak(22, "Großvenediger", 47.1097, 12.3483, 3657),
        peak(23, "Wildspitze", 46.8917, 10.8642, 3768),
        // Pyrenees
        peak(24, "Aneto", 42.6322, 0.6572, 3404),
        peak(25, "Monte Perdido", 42.6639, -0.0219, 3355),
        peak(26, "Vignemale", 42.7714, -0.1458, 3298),
        peak(27, "Pic du Midi de Bigorre", 42.9367, 0.1428, 2872),
        peak(28, "Canigou", 42.5186, 2.4572, 2784),
        // Massif central et France
        peak(29, "Puy de Sancy", 45.5286, 2.8139, 1885),
        peak(30, "Mont Ventoux", 44.1725, 5.2789, 1909),
        peak(31, "Mont Aigoual", 44.1219, 3.5861, 1565),
        peak(32, "Puy de Dôme", 45.7767, 2.9622, 1464),
        peak(33, "Puy Mary", 45.0511, 2.6719, 1783),
        peak(34, "Barre des Écrins", 44.9214, 6.3958, 4102),
        peak(35, "La Meije", 45.0025, 6.3469, 3984),
        peak(36, "Pelvoux", 44.9656, 6.4211, 3946),
        peak(37, "Crêt de la Neige", 46.4339, 6.0386, 1720),
        peak(38, "Grand Ballon", 47.9057, 7.0994, 1424),
        // Corse
        peak(39, "Monte Cinto", 42.3936, 8.9239, 2706),
        peak(40, "Monte Rotondo", 42.2142, 9.0558, 2622),
        peak(41, "Paglia Orba", 42.2856, 8.8967, 2525),
        peak(42, "Monte d'Oro", 42.1717, 9.0517, 2389),
        // Iles Britanniques et Irlande
        peak(43, "Ben Nevis", 56.7969, -5.0036, 1345),
        peak(44, "Yr Wyddfa (Snowdon)", 53.0685, -4.0763, 1085),
        peak(45, "Scafell Pike", 54.4543, -3.2119, 978),
        peak(46, "Carrauntoohil", 52.0587, -9.7426, 1038),
        peak(47, "Slieve Donard", 54.1972, -5.9286, 850),
        // Iberie et Canaries
        peak(48, "Mulhacén", 37.0533, -3.3117, 3479),
        peak(49, "Teide", 28.2722, -16.6425, 3715),
        peak(50, "Roque Nublo", 27.9739, -15.5964, 1813),
        // Italie
        peak(51, "Etna", 37.7510, 14.9934, 3357),
        peak(52, "Corno Grande", 42.1669, 13.5689, 2912),
        // Balkans et Europe de l'Est
        peak(53, "Mytikas (Olympe)", 40.0917, 22.3500, 2918),
        peak(54, "Musala", 42.1792, 23.5853, 2925),
        peak(55, "Gerlachovský štít", 49.1644, 20.1344, 2655),
        peak(56, "Rysy", 49.1794, 20.0878, 2499),
        peak(57, "Śnieżka", 50.7360, 15.7400, 1603),
        // Europe du Nord
        peak(58, "Galdhøpiggen", 61.6364, 8.3117, 2469),
        peak(59, "Glittertind", 61.6386, 8.3072, 2452),
        peak(60, "Kebnekaise", 67.8894, 18.5431, 2096),
        peak(61, "Halti", 69.4444, 20.6069, 1324),
        // Cols (saddle) — identification visuelle violette
        peak(100, "Col de l'Izoard", 44.8300, 6.7350, 2361, kind = PeakKind.SADDLE),
        peak(101, "Col du Galibier", 45.0533, 6.4083, 2642, kind = PeakKind.SADDLE),
        peak(102, "Col de la Vanoise", 45.3720, 6.7700, 2599, kind = PeakKind.SADDLE),
        peak(103, "Col de Tende", 44.1500, 7.5833, 1871, kind = PeakKind.SADDLE),
        peak(104, "Col d'Aubisque", 42.9000, -0.4167, 1709, kind = PeakKind.SADDLE),
        peak(105, "Col du Tourmalet", 42.9083, -0.0547, 2115, kind = PeakKind.SADDLE),
    )
}
