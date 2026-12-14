package com.example.chat

import java.io.File

/**
 * Resolves main-source files for the source-contract tests.
 *
 * Gradle runs local unit tests with the module directory (app/) as the working
 * directory, while a run started from the repository root sees the whole tree.
 * The tests name their files from the repository root ("app/src/main/..."), so
 * a plain relative File() only resolves in one of those two cases. [read] finds
 * the app module's src/main from either starting point, accepts a path under
 * src/main/kotlin or src/main/java, and throws with the paths it searched when
 * the file is genuinely missing instead of letting a typo pass silently.
 */
object SourceTree {
    /** The app module's src/main directory. */
    val main: File by lazy { locateMainDir() }

    /** Reads a main-source file named from the repository root. */
    fun read(relativePath: String): String = file(relativePath).readText()

    /** Code lines only: this repo keeps superseded implementations as "//" comments. */
    fun liveCode(text: String): String = text.lineSequence()
        .filterNot { it.trimStart().startsWith("//") }
        .joinToString("\n")

    fun file(relativePath: String): File {
        val relative = relativePath.removePrefix("./")
            .removePrefix("app/src/main/")
            .removePrefix("src/main/")
        val candidates = buildList {
            add(main.resolve(relative))
            if (!relative.startsWith("kotlin/") && !relative.startsWith("java/")) {
                add(main.resolve("kotlin").resolve(relative))
                add(main.resolve("java").resolve(relative))
            }
        }
        return candidates.firstOrNull { it.isFile } ?: throw AssertionError(
            "Source file '$relativePath' not found. Searched: " + candidates.joinToString()
        )
    }

    private fun locateMainDir(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            File(dir, "src/main").takeIf { it.isDirectory }?.let { return it }
            File(dir, "app/src/main").takeIf { it.isDirectory }?.let { return it }
            dir = dir.parentFile
        }
        throw IllegalStateException(
            "Could not find src/main from working directory " + System.getProperty("user.dir")
        )
    }
}
