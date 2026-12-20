import org.gradle.api.DefaultTask
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import java.io.File
import org.gradle.api.file.DirectoryProperty

abstract class BitchartGeneratorTask : DefaultTask() {
    @get:InputDirectory
    abstract val bitchartDir: DirectoryProperty

    @get:OutputDirectory
    abstract val bitchartsGeneratedDir: DirectoryProperty

    @get:OutputDirectory
    abstract val sourceGeneratedDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val inputDir = bitchartDir.get().asFile
        val generatedResDir = bitchartsGeneratedDir.get().asFile
        val kotlinFile = sourceGeneratedDir.get().asFile.resolve("CompiledBitcharts.kt")

        val bitchartFiles = inputDir.listFiles()
            ?.asSequence().orEmpty()
            .filter { it.name.endsWith(".csv") }
            .sortedBy { it.name }
        compileBitcharts(inputDir, generatedResDir, bitchartFiles)
        compileKotlin(kotlinFile, bitchartFiles)
    }

    fun compileKotlin(kotlinFile: File, bitmapFiles: Sequence<File>) {
        val ids = mutableSetOf<String>()
        val variants = mutableMapOf<String, MutableSet<String>>()
        for (file in bitmapFiles) {
            val filename = file.nameWithoutExtension

            val split = filename.split('_', limit = 2)
            val name = split.getOrNull(0) ?: filename
            val variant = split.getOrNull(1)

            ids += name
            variant?.let {
                val variant = variants.getOrPut(name) { mutableSetOf() }
                variant += it
            }
        }

        fun str(it: String) = "\"${it}\""
        val kotlin = """
            @file:Suppress("unused")
            
            /** This file is generated at compile-time. Mainly exists because Java has no nice way to list directories */
            object CompiledBitcharts {
                val ids = mutableSetOf(${ids.joinToString(", ") { str(it) }})
                val variants = mutableMapOf(
                    ${variants.map { (k, v) -> "${str(k)} to mutableSetOf(${v.joinToString(", ") { str(it) }})" }.joinToString(", ")}
                )
            }
        """.trimIndent()
        kotlinFile.parentFile?.mkdirs()
        kotlinFile.writeText(kotlin)
    }

    fun compileBitcharts(inputDir: File, generatedResDir: File, files: Sequence<File>) {
        for (file in files) {
            val file = File(inputDir, file.name)
            val lines = file.readLines()
            val keys = mutableSetOf<String>()
            var localBit = 1
            var globalBit = 1
            var bottomDrawer = false
            val out = StringBuilder("{\n")

            for ((i, line) in lines.withIndex()) {
                if (line.isEmpty()) continue

                // CSV header
                if (i == 0 && line.firstOrNull()?.isLetter() == true) continue

                val split = line.split(',').toMutableList()
                if (split.size == 1) split.add("")
                split[0] = split[0].trim()
                split[1] = split[1].trim()

                // Counting the bit ID
                if (split[0].isNotEmpty()) {
                    localBit = split[0].toIntOrNull() ?: error("Bad ID '${split[0]}'")
                    if (localBit < globalBit)
                        bottomDrawer = true
                }
                globalBit = if (bottomDrawer) localBit + 150 else localBit

                val fixture = split[1].trim().lowercase()
                var name = split[2].trim().lowercase()
                if (fixture.isEmpty()) continue
                if (name.isEmpty() || name == "blank" || "n/a" in name) continue

                name = "$fixture.$name"
                    .replace(" ", "_")
                    .replace("/", "_")
                    .replace("+", "and")
                    .replace("_#", "")
                    .replace("-", "")
                    .replace("(", "")
                    .replace(")", "")

                if (name !in keys) keys.add(name)
                out.append("\t\"$name\": $globalBit")
                if (i < lines.size - 1)
                    out.appendLine(",")
                else
                    out.appendLine()
            }
            out.appendLine("}")

            val outPath = File(generatedResDir, "${file.nameWithoutExtension}.json")
            outPath.writeText(out.toString())
            println("Built ${keys.size} keys for '${file.nameWithoutExtension}'")
        }
    }
}