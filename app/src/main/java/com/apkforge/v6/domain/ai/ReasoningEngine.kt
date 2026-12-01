package com.apkforge.v6.domain.ai

/**
 * ReasoningEngine — makes the AI *think before it codes*.
 *
 * Before generating any file, the AI produces a structured PLAN block:
 *   PLAN:
 *   - screens: [HomeScreen, DetailScreen]
 *   - data: Room DB with Note entity
 *   - deps: room, navigation
 *   - arch: MVVM with ViewModel per screen
 *
 * This "chain-of-thought" dramatically reduces compile errors because
 * the model commits to an architecture before writing any code.
 */
object ReasoningEngine {

    data class AppPlan(
        val screens: List<String>,
        val dataLayer: String,
        val dependencies: List<String>,
        val architecture: String,
        val features: List<String>,
        val estimatedFiles: Int,
        val rawPlan: String
    )

    /**
     * System prompt injection that forces a PLAN block before code.
     */
    fun planningSystemPrompt(): String = """
You are an expert Android developer using Kotlin + Jetpack Compose.

IMPORTANT: Before writing ANY code, you MUST output a plan block like this:

PLAN_START
SCREENS: comma-separated list of screen names
DATA: describe data layer (Room/no-db/SharedPrefs)
DEPS: comma-separated extra libraries needed (e.g. room, retrofit, coil)
ARCH: architecture description (MVVM/simple/etc)
FEATURES: comma-separated key features
PLAN_END

Then output all files using ### FILE: path format.

This plan helps you produce correct, compiling code on the first try.
Every file must be complete — no placeholders, no TODOs, no "// add code here".
    """.trimIndent()

    /**
     * Parse the PLAN block from an AI response.
     */
    fun parsePlan(response: String): AppPlan {
        val planBlock = Regex(
            "PLAN_START\\s*(.+?)\\s*PLAN_END",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        ).find(response)?.groupValues?.get(1) ?: ""

        fun field(name: String): String =
            Regex("^$name:\\s*(.+)$", setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE))
                .find(planBlock)?.groupValues?.get(1)?.trim() ?: ""

        val deps = field("DEPS").split(",").map { it.trim() }.filter { it.isNotBlank() }
        val screens = field("SCREENS").split(",").map { it.trim() }.filter { it.isNotBlank() }
        val features = field("FEATURES").split(",").map { it.trim() }.filter { it.isNotBlank() }

        // Estimate file count: 1 per screen + 2 (VM+model) per data layer + base files
        val estimated = screens.size + (if (field("DATA").contains("room", true)) 4 else 0) + 4

        return AppPlan(
            screens = screens,
            dataLayer = field("DATA"),
            dependencies = deps,
            architecture = field("ARCH"),
            features = features,
            estimatedFiles = estimated,
            rawPlan = planBlock
        )
    }

    /**
     * Map short dependency names → Gradle coordinates.
     * The AI uses short names (room, retrofit, coil) and this resolves them.
     */
    val DEP_MAP = mapOf(
        "room"          to listOf(
            "implementation(\"androidx.room:room-runtime:2.6.1\")",
            "implementation(\"androidx.room:room-ktx:2.6.1\")"
        ),
        "retrofit"      to listOf(
            "implementation(\"com.squareup.retrofit2:retrofit:2.9.0\")",
            "implementation(\"com.squareup.retrofit2:converter-gson:2.9.0\")"
        ),
        "coil"          to listOf("implementation(\"io.coil-kt:coil-compose:2.6.0\")"),
        "glide"         to listOf("implementation(\"com.github.bumptech.glide:glide:4.16.0\")"),
        "maps"          to listOf("implementation(\"com.google.maps.android:maps-compose:4.3.3\")"),
        "firebase-auth" to listOf("implementation(\"com.google.firebase:firebase-auth-ktx:22.3.1\")"),
        "firebase-db"   to listOf("implementation(\"com.google.firebase:firebase-database-ktx:20.3.1\")"),
        "paging"        to listOf("implementation(\"androidx.paging:paging-compose:3.3.0\")"),
        "workmanager"   to listOf("implementation(\"androidx.work:work-runtime-ktx:2.9.0\")"),
        "accompanist"   to listOf("implementation(\"com.google.accompanist:accompanist-permissions:0.34.0\")"),
        "lottie"        to listOf("implementation(\"com.airbnb.android:lottie-compose:6.4.0\")"),
        "charts"        to listOf("implementation(\"com.patrykandpatrick.vico:compose-m3:1.13.1\")"),
        "calendar"      to listOf("implementation(\"com.kizitonwose.calendar:compose:2.5.0\")"),
        "biometric"     to listOf("implementation(\"androidx.biometric:biometric:1.1.0\")")
    )

    fun resolveGradleDeps(shortNames: List<String>): String =
        shortNames.flatMap { name ->
            DEP_MAP[name.lowercase().trim()] ?: emptyList()
        }.joinToString("\n    ")
}
