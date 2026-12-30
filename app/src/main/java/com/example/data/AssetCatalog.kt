package com.example.data

/**
 * Deterministic procedural 3D Vault generating 2,400 unique Characters and
 * 4,800 ready-to-use 3D Assets (7,200 total items) with zero APK bloat.
 */
data class VaultItem(
    val id: String,
    val name: String,
    val kind: String, // "CHARACTER" or "ASSET"
    val category: String,
    val polyCountK: Int,
    val lodLevel: String,
    val packTag: String,
    val colorHex: String,
    val defaultClip: String,
    val shapeCode: Int, // 0..7 procedural 3D silhouette family
    val roleStyle: String = "AUTO"
)

object AssetCatalog {
    const val TOTAL_CHARACTERS = 2400
    const val TOTAL_ASSETS = 4800
    const val TOTAL_LIBRARY_COUNT = TOTAL_CHARACTERS + TOTAL_ASSETS

    val characterCategories = listOf(
        "Rail Operators",
        "Structural Engineers",
        "Astronauts",
        "Deep-Sea Divers",
        "Tactical Crew",
        "Civilian Cast",
        "Robotics & Drones",
        "Historical Icons"
    )

    val assetCategories = listOf(
        "Locomotives & Rail",
        "Spacecraft & Modules",
        "Submersibles & Marine",
        "Heavy Machinery",
        "Bridges & Structures",
        "Props & Telemetry",
        "Terrain & Cutaways",
        "Lighting & VFX"
    )

    private val characterRoles = mapOf(
        "Rail Operators" to listOf("Engineer", "Dispatcher", "Brakeman", "Signal Officer", "Inspector", "Conductor"),
        "Structural Engineers" to listOf("Architect", "Surveyor", "Welder", "Safety Lead", "Crane Tech", "CAD Specialist"),
        "Astronauts" to listOf("Commander", "EVA Specialist", "Flight Pilot", "Payload Tech", "Orbital Medic", "Dock Lead"),
        "Deep-Sea Divers" to listOf("Aquanaut", "ROV Pilot", "Hull Diver", "Sonar Officer", "Deck Chief", "Bathymeter"),
        "Tactical Crew" to listOf("Rescue Lead", "Hazard Tech", "Air Marshal", "Field Medic", "Radio Spec", "Recon"),
        "Civilian Cast" to listOf("Commuter", "Journalist", "Analyst", "Scientist", "Archivist", "Observer"),
        "Robotics & Drones" to listOf("Survey Bot", "Cargo Drone", "Track Unit", "Weld Arm", "Micro Quad", "Crawler"),
        "Historical Icons" to listOf("Rail Pioneer", "Bridge Builder", "Aviator", "Captain", "Draftsman", "Machinist")
    )

    private val assetNouns = mapOf(
        "Locomotives & Rail" to listOf("Bullet Nose", "Freight Loco", "Bogie Wheelset", "Boxcar", "Pantograph", "Track Switch"),
        "Spacecraft & Modules" to listOf("Docking Ring", "Crew Capsule", "Solar Truss", "Thruster Bell", "Airlock Hatch", "Sat Dish"),
        "Submersibles & Marine" to listOf("Bathyscaphe", "Pressure Sphere", "Propeller Pod", "Ballast Tank", "Sonar Array", "Buoy Beacon"),
        "Heavy Machinery" to listOf("Gantry Crane", "Hydraulic Press", "Turbine Rotor", "Excavator Arm", "Winch Drum", "Generator"),
        "Bridges & Structures" to listOf("Steel Truss", "Arch Pier", "Cable Tower", "Catwalk Span", "Bulkhead Wall", "I-Beam Rig"),
        "Props & Telemetry" to listOf("Radar Console", "Signal Mast", "Black Box", "Gauge Rack", "Control Desk", "Pressure Valve"),
        "Terrain & Cutaways" to listOf("Canyon Slab", "Cliff Strata", "Tunnel Bore", "Deck Plate", "Seabed Trench", "Grid Plinth"),
        "Lighting & VFX" to listOf("Volumetric Cone", "Amber Beacon", "Arc Spark", "Steam Plume", "HUD Ring", "Rim Spot")
    )

    private val prefixes = listOf(
        "Mk-I", "Mk-II", "Mk-III", "Mk-IV", "Pro", "Core", "Zero", "Apex",
        "Nova", "Vector", "Heavy", "Stealth", "Matte", "Cutaway", "Prime", "Atlas",
        "Iso", "Titan", "Flux", "Delta"
    )

    private val paletteHexes = listOf(
        "#00E5FF", "#FFB300", "#00E676", "#64B5F6", "#FF7043",
        "#B0BEC5", "#FFD54F", "#4DD0E1", "#90CAF9", "#F48FB1"
    )

    private val packTags = listOf("S0-Docu", "RailPack", "OrbitalHD", "DeepBay", "CoreRig", "Studio4K")
    private val lodLevels = listOf("LOD0 • 4K", "LOD1 • 2K", "LOD2 • HD")

    val allItems: List<VaultItem> by lazy {
        buildList(TOTAL_LIBRARY_COUNT) {
            // 2,400 Characters (300 per category)
            characterCategories.forEachIndexed { catIndex, category ->
                val roles = characterRoles[category].orEmpty()
                val clip = when (catIndex) {
                    6 -> "HOVER"
                    1, 0 -> "INSPECT"
                    else -> "WALK"
                }
                for (i in 0 until 300) {
                    val globalIdx = catIndex * 300 + i + 1
                    val role = roles[i % roles.size]
                    val prefix = prefixes[(i / roles.size) % prefixes.size]
                    val series = ((i / (roles.size * prefixes.size)) + 1)
                    val variant = String.format("%02d", (i % 99) + 1)
                    val color = paletteHexes[(catIndex + i) % paletteHexes.size]
                    add(
                        VaultItem(
                            id = "chr_${String.format("%04d", globalIdx)}",
                            name = "$prefix $role #$variant",
                            kind = "CHARACTER",
                            category = category,
                            polyCountK = 18 + (globalIdx * 7) % 64,
                            lodLevel = lodLevels[globalIdx % lodLevels.size],
                            packTag = "${packTags[catIndex % packTags.size]} v$series",
                            colorHex = color,
                            defaultClip = clip,
                            shapeCode = catIndex
                        )
                    )
                }
            }

            // 4,800 Assets (600 per category)
            assetCategories.forEachIndexed { catIndex, category ->
                val nouns = assetNouns[category].orEmpty()
                val clip = when (catIndex) {
                    3, 1 -> "ROTATE"
                    7 -> "PULSE"
                    else -> "STATIC".takeIf { false } ?: "IDLE"
                }
                for (i in 0 until 600) {
                    val globalIdx = catIndex * 600 + i + 1
                    val noun = nouns[i % nouns.size]
                    val prefix = prefixes[(i / nouns.size) % prefixes.size]
                    val series = ((i / (nouns.size * prefixes.size)) + 1)
                    val variant = String.format("%03d", (i % 199) + 1)
                    val color = paletteHexes[(catIndex * 2 + i + 1) % paletteHexes.size]
                    add(
                        VaultItem(
                            id = "ast_${String.format("%04d", globalIdx)}",
                            name = "$prefix $noun $variant",
                            kind = "ASSET",
                            category = category,
                            polyCountK = 8 + (globalIdx * 11) % 140,
                            lodLevel = lodLevels[globalIdx % lodLevels.size],
                            packTag = "${packTags[(catIndex + 2) % packTags.size]} v$series",
                            colorHex = color,
                            defaultClip = clip,
                            shapeCode = catIndex
                        )
                    )
                }
            }
        }
    }

    val storyStickmanItems: List<VaultItem> by lazy {
        listOf(
            VaultItem(
                id = "stk_outlaw",
                name = "Outlaw Kid",
                kind = "CHARACTER",
                category = "Historical Icons",
                polyCountK = 12,
                lodLevel = "2.5D • 60FPS",
                packTag = "Stick2.5D",
                colorHex = "#E53935",
                defaultClip = "WRENCH",
                shapeCode = 7,
                roleStyle = "OUTLAW"
            ),
            VaultItem(
                id = "stk_sheriff",
                name = "Sheriff",
                kind = "CHARACTER",
                category = "Historical Icons",
                polyCountK = 14,
                lodLevel = "2.5D • 60FPS",
                packTag = "Stick2.5D",
                colorHex = "#D87A3C",
                defaultClip = "LAUGH",
                shapeCode = 7,
                roleStyle = "SHERIFF"
            ),
            VaultItem(
                id = "stk_police",
                name = "Police Officer",
                kind = "CHARACTER",
                category = "Tactical Crew",
                polyCountK = 12,
                lodLevel = "2.5D • 60FPS",
                packTag = "Stick2.5D",
                colorHex = "#1E88E5",
                defaultClip = "WAVE",
                shapeCode = 4,
                roleStyle = "POLICE"
            ),
            VaultItem(
                id = "stk_conductor",
                name = "Rail Conductor",
                kind = "CHARACTER",
                category = "Rail Operators",
                polyCountK = 13,
                lodLevel = "2.5D • 60FPS",
                packTag = "Stick2.5D",
                colorHex = "#3949AB",
                defaultClip = "WAVE",
                shapeCode = 0,
                roleStyle = "CONDUCTOR"
            ),
            VaultItem(
                id = "stk_getaway_car",
                name = "Getaway Truck",
                kind = "ASSET",
                category = "Locomotives & Rail",
                polyCountK = 28,
                lodLevel = "2.5D • 60FPS",
                packTag = "Stick2.5D",
                colorHex = "#FBC02D",
                defaultClip = "DRIVE",
                shapeCode = 0,
                roleStyle = "GETAWAY_CAR"
            ),
            VaultItem(
                id = "stk_sheriff_car",
                name = "Sheriff Cruiser",
                kind = "ASSET",
                category = "Locomotives & Rail",
                polyCountK = 26,
                lodLevel = "2.5D • 60FPS",
                packTag = "Stick2.5D",
                colorHex = "#263238",
                defaultClip = "DRIVE",
                shapeCode = 0,
                roleStyle = "SHERIFF_CAR"
            ),
            VaultItem(
                id = "stk_train",
                name = "Midnight Express",
                kind = "ASSET",
                category = "Locomotives & Rail",
                polyCountK = 42,
                lodLevel = "2.5D • 60FPS",
                packTag = "Stick2.5D",
                colorHex = "#1F2937",
                defaultClip = "DRIVE",
                shapeCode = 0,
                roleStyle = "TRAIN"
            ),
            VaultItem(
                id = "stk_sparks",
                name = "Rail Sparks VFX",
                kind = "ASSET",
                category = "Lighting & VFX",
                polyCountK = 4,
                lodLevel = "VFX • 60FPS",
                packTag = "StickFX",
                colorHex = "#FFD54F",
                defaultClip = "SPARKS",
                shapeCode = 7,
                roleStyle = "SPARKS"
            ),
            VaultItem(
                id = "stk_splash",
                name = "Water Splash VFX",
                kind = "ASSET",
                category = "Lighting & VFX",
                polyCountK = 5,
                lodLevel = "VFX • 60FPS",
                packTag = "StickFX",
                colorHex = "#4FC3F7",
                defaultClip = "SPLASH",
                shapeCode = 7,
                roleStyle = "SPLASH"
            ),
            VaultItem(
                id = "stk_explosion",
                name = "Impact Boom VFX",
                kind = "ASSET",
                category = "Lighting & VFX",
                polyCountK = 6,
                lodLevel = "VFX • 60FPS",
                packTag = "StickFX",
                colorHex = "#FF7043",
                defaultClip = "EXPLODE",
                shapeCode = 7,
                roleStyle = "EXPLOSION"
            ),
            VaultItem(
                id = "stk_gauge",
                name = "56\" Gauge Callout",
                kind = "ASSET",
                category = "Props & Telemetry",
                polyCountK = 2,
                lodLevel = "HUD • 60FPS",
                packTag = "StickFX",
                colorHex = "#00E5FF",
                defaultClip = "PULSE",
                shapeCode = 5,
                roleStyle = "GAUGE_CALLOUT"
            )
        )
    }

    val quickDockItems: List<VaultItem> by lazy {
        storyStickmanItems + listOf(
            allItems.first { it.id == "chr_0001" },
            allItems.first { it.id == "chr_0601" },
            allItems.first { it.id == "chr_1801" },
            allItems.first { it.id == "ast_0001" },
            allItems.first { it.id == "ast_1201" }
        )
    }

    fun filter(
        kind: String, // "CHARACTER", "ASSET", or "FAVORITE"
        category: String?,
        query: String,
        favoriteIds: Set<String>
    ): List<VaultItem> {
        val trimmed = query.trim().lowercase()
        return allItems.filter { item ->
            val matchesKind = when (kind) {
                "FAVORITE" -> item.id in favoriteIds
                else -> item.kind == kind
            }
            val matchesCategory = category == null || category == "All" || item.category == category
            val matchesQuery = trimmed.isEmpty() ||
                item.name.lowercase().contains(trimmed) ||
                item.category.lowercase().contains(trimmed) ||
                item.packTag.lowercase().contains(trimmed) ||
                item.id.lowercase().contains(trimmed)
            matchesKind && matchesCategory && matchesQuery
        }
    }

    fun findById(id: String): VaultItem? =
        storyStickmanItems.firstOrNull { it.id == id } ?: allItems.firstOrNull { it.id == id }
}
