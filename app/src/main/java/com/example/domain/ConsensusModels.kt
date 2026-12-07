package com.example.domain

data class EngineCandidate(
    val engineName: String,
    val text: String,
    val weight: Double,
    val probabilityPercent: Int,
    val isWinner: Boolean = false,
    val status: String = "OK"
)

data class QuantumConsensusResult(
    val finalAnswer: String,
    val webContextSnippet: String?,
    val candidates: List<EngineCandidate>,
    val collapsedEngineName: String,
    val consensusDurationMs: Long,
    val uncertainties: List<String> = emptyList(),
    val sources: List<ResearchSource> = emptyList()
)

data class ResearchSource(
    val title: String,
    val snippet: String,
    val url: String? = null,
    val imageUrl: String? = null
)

data class SatelliteQuery(
    val regionName: String,
    val west: Double,
    val south: Double,
    val east: Double,
    val north: Double,
    val observationDate: String
)

data class SatelliteImageryResult(
    val query: SatelliteQuery,
    val imageryUrl: String,
    val source: String = "NASA GIBS",
    val note: String = "Public Earth-observation imagery (MODIS Terra TrueColor). Not a live satellite camera feed."
)

object SatellitePresets {
    val presets = listOf(
        SatelliteQuery("Sahara Desert (Richat Structure)", -12.5, 20.0, -10.5, 22.0, "2024-06-15"),
        SatelliteQuery("Grand Canyon, USA", -114.0, 35.5, -111.5, 36.8, "2024-07-20"),
        SatelliteQuery("Amazon River Basin", -62.0, -4.5, -59.5, -2.5, "2024-08-10"),
        SatelliteQuery("Swiss Alps (Matterhorn)", 7.0, 45.5, 8.5, 46.5, "2024-09-01"),
        SatelliteQuery("Nile River Delta, Egypt", 29.5, 29.5, 32.5, 31.8, "2024-05-18"),
        SatelliteQuery("Himalayas & Mt. Everest", 86.0, 27.2, 88.0, 28.5, "2024-10-12"),
        SatelliteQuery("Tokyo Bay, Japan", 139.3, 35.2, 140.2, 35.9, "2024-04-25"),
        SatelliteQuery("Great Barrier Reef, Australia", 145.0, -18.0, 148.0, -15.5, "2024-11-05")
    )

    fun buildGibsUrl(query: SatelliteQuery): String {
        return "https://gibs.earthdata.nasa.gov/wms/epsg4326/best/wms.cgi" +
                "?SERVICE=WMS&REQUEST=GetMap&VERSION=1.1.1" +
                "&LAYERS=MODIS_Terra_CorrectedReflectance_TrueColor" +
                "&STYLES=&FORMAT=image/jpeg" +
                "&SRS=EPSG:4326" +
                "&BBOX=${query.west},${query.south},${query.east},${query.north}" +
                "&WIDTH=1024&HEIGHT=512" +
                "&TIME=${query.observationDate}"
    }
}
