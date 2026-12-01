package com.apkforge.v6.domain.build

object LogParser {

    private val ansi        = Regex("\u001B\\[[0-9;]*[A-Za-z]")
    private val timestamp   = Regex("""^\s*\d{4}-\d{2}-\d{2}T[\d:.]+Z\s?""")
    private val runnerPath  = Regex("""/home/runner/work/[^/\s]+/[^/\s]+/""")
    private val errorHit    = Regex(
        """(^e:\s|(?<![a-zA-Z])(error|ERROR)\b|FAILURE:|What went wrong|Execution failed|AAPT:|Could not (resolve|find)\s|Manifest merger|Duplicate class|Unresolved reference|cannot find symbol|FAILED\b|Build scan|> Task .*FAILED)""",
        setOf(RegexOption.IGNORE_CASE)
    )

    private val buildStageHints = listOf(
        "assembleDebug" to "Compiling debug build",
        "assembleRelease" to "Compiling release build",
        "> Task :app:compile" to "Compiling Kotlin/Java",
        "> Task :app:process" to "Processing resources",
        "> Task :app:package" to "Packaging APK",
        "> Task :app:sign" to "Signing APK",
        "BUILD SUCCESSFUL" to "Build complete",
        "BUILD FAILED" to "Build failed"
    )

    /** Extract only error-related lines from a full GitHub Actions log. */
    fun extractErrors(raw: String, maxChars: Int = 7000): String {
        val lines = raw.lines()
            .map { ansi.replace(timestamp.replace(runnerPath.replace(it, ""), ""), "") }

        val start = lines.indexOfFirst { "assembleDebug" in it || "assembleRelease" in it }
            .coerceAtLeast(0)
        val relevant = lines.drop(start)

        val keep = java.util.TreeSet<Int>()
        for ((i, line) in relevant.withIndex()) {
            if (errorHit.containsMatchIn(line)) {
                (i..minOf(i + 2, relevant.size - 1)).forEach { keep.add(it) }
            }
        }

        val picked = if (keep.isEmpty()) relevant.takeLast(60) else keep.map { relevant[it] }
        val text = picked.filter { it.isNotBlank() }.take(90).joinToString("\n")
        return if (text.length > maxChars) text.take(maxChars) else text
    }

    /** Parse a log to identify the current build stage. */
    fun currentStage(log: String): String {
        var stage = "Waiting for runner"
        for (line in log.lines().asReversed()) {
            for ((hint, label) in buildStageHints) {
                if (hint in line) return label
            }
        }
        return stage
    }

    /** Count warnings in the log. */
    fun countWarnings(log: String): Int =
        log.lines().count { it.contains("warning:", ignoreCase = true) }

    /** Returns true if the log indicates a dependency resolution failure. */
    fun isDependencyError(log: String): Boolean =
        log.contains("Could not resolve", ignoreCase = true) ||
                log.contains("Could not find", ignoreCase = true) ||
                log.contains("Failed to resolve", ignoreCase = true)
}
