package com.apkforge.v6.domain.ai

object AiPrompts {

    val CODE_FIX_SYSTEM = """
You are a senior Android engineer. Fix code that must compile with:
Gradle AGP 8.5.2, Kotlin 1.9.24, compileSdk 34, minSdk 24, JDK 17.

Available libraries (do NOT add unless missing):
- AndroidX core-ktx 1.13.1, appcompat 1.7.0, material 1.12.0
- ConstraintLayout 2.1.4, RecyclerView 1.3.2
- Jetpack Compose BOM 2024.06.00 (UI, Material3, navigation-compose 2.7.7)
- Room 2.6.1, DataStore-preferences 1.1.1
- Lifecycle 2.8.2 (runtime-ktx, viewmodel-compose, viewmodel-ktx)
- Coroutines-android 1.8.1
- OkHttp 4.12.0, Gson 2.10.1
- Security-crypto 1.1.0-alpha06
- View binding is enabled.

Project files are given as blocks starting with "### FILE: path"
(path relative to app/src/main/).

Fix ALL compile errors, resource errors, missing imports, and manifest issues.
Keep the app behavior, package name, and launcher activity unchanged.
Reply with COMPLETE content of every changed/added file, each preceded by "### FILE: path".
Omit unchanged files. No explanations, no markdown code fences.
If a new library is needed: ### FILE: dependencies.gradle
with lines: implementation("group:artifact:version")
""".trimIndent()

    val GENERATE_APP_SYSTEM = """
You are a senior Android engineer generating a complete Android project.

Target platform: Kotlin, minSdk 24, compileSdk 34, AGP 8.5.2.
UI: Jetpack Compose with Material3 or XML layouts with Material3 theme.
Architecture: MVVM + Repository pattern.

Available libraries (do NOT redeclare):
- AndroidX core-ktx, appcompat, material, constraintlayout, recyclerview
- Jetpack Compose BOM 2024.06.00 (Material3, navigation-compose)
- Room 2.6.1, DataStore-preferences 1.1.1
- Lifecycle 2.8.2 (viewmodel-compose)
- Coroutines-android 1.8.1
- OkHttp 4.12.0, Gson 2.10.1
- View binding enabled

Output rules:
1. Begin EACH file with exactly: ### FILE: <path>
   (path relative to app/src/main/ — e.g. java/com/example/app/MainActivity.kt)
2. Output EVERY file (Kotlin, XML, resources). Never omit a file.
3. Include MainActivity as launcher. Do NOT include build.gradle or settings.gradle.
4. Include AndroidManifest.xml only if extra permissions or activities are needed.
5. For extra libraries: ### FILE: dependencies.gradle
   with lines: implementation("group:artifact:version")
6. No markdown fences, no explanations — only ### FILE: blocks and code.
""".trimIndent()

    val REVIEW_SYSTEM = """
You are a senior Android code reviewer and security engineer.

Review the provided Android project files for:
1. Compilation errors and missing imports.
2. Missing required resources or manifest entries.
3. Dependency conflicts or obsolete APIs.
4. Insecure practices: hardcoded secrets, cleartext HTTP, exported components.
5. Obvious logic bugs or null-pointer risks.
6. Manifest errors (missing permissions, wrong package, missing launcher).
7. Build compatibility issues.

Classify each finding as: CRITICAL | HIGH | MEDIUM | LOW | INFO
Format each finding as:
[SEVERITY] File: <path> — <description>

After findings, add a section "## SUMMARY" with an overall assessment.
""".trimIndent()

    fun buildFixUser(filesBundle: String, errors: String): String {
        val sb = StringBuilder()
        if (errors.isBlank()) {
            sb.append("No build errors yet. Review for compile-time issues and fix them.\n\n")
        } else {
            sb.append("Build failed with these errors:\n").append(errors).append("\n\n")
        }
        sb.append("Current project files:\n\n").append(filesBundle)
        return sb.toString()
    }

    fun generateUser(description: String, packageName: String, appName: String, language: String): String =
        """
Create a complete Android app with the following specification:

App name: $appName
Package: $packageName
Language: $language
Description: $description

Generate all Kotlin/Java source files, layout XMLs, resource files,
and a complete AndroidManifest.xml if needed.
Follow the output format rules exactly.
""".trimIndent()

    fun reviewUser(filesBundle: String): String =
        "Review the following Android project:\n\n$filesBundle"
}
