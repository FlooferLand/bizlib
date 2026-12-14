import com.flooferland.bizlib.formats.KotlinRshowFormat
import com.flooferland.bizlib.formats.RshowFormat
import io.kotest.core.spec.style.FunSpec
import io.kotest.engine.concurrency.TestExecutionMode
import io.kotest.matchers.comparables.*
import io.kotest.matchers.file.exist
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import org.junit.jupiter.api.fail
import utils.Bytes
import kotlin.io.path.Path
import kotlin.io.path.div
import kotlin.io.path.fileSize

class RshwTest : FunSpec({
    val showDir: File? = (System.getProperty("SHOW_DIR") ?: "D:/Animatronics/Show tapes").let { Path(it).toFile() }

    context("Test a ton of files").config(enabledIf = { showDir != null }) {
        if (showDir != null) showDir should exist()
        val format = KotlinRshowFormat()
        val shows = showDir!!.listFiles { with(it.extension) { this != "shw" && endsWith("shw") } }

        for (show in requireNotNull(shows)) {
            if (show.isDirectory) {
                println("Skipping directory '${show.name}'")
                continue
            }

            val fileSize = show.toPath().fileSize()
            val freeMemory = Runtime.getRuntime().freeMemory()
            if (fileSize > freeMemory) {
                fail("Out of memory (Needed ${Bytes.format(fileSize)}, found ${Bytes.format(freeMemory)})")
            }

            test("Reading '${show.name}'").config(blockingTest = true) {
                show.inputStream().use {
                    val data = format.read(it)
                    data.signal.size shouldBeGreaterThan 10
                    data.audio.size shouldBeGreaterThan 10
                    data.video.size shouldBeGreaterThanOrEqualTo 0
                }
            }
        }
    }

    context("Read an rshow file from disk") {
        lateinit var rshowFile: InputStream

        beforeTest {
            rshowFile = Files.newInputStream(Shared.testDir / "1 - Mouth.rshw")
        }

        test("Parse a sample file") {
            val format = RshowFormat()
            val data = format.read(rshowFile)
            var count = 0
            fun expect(enabled: Boolean) {
                val expected = if (enabled) 185 else 0
                val value = data.signal[count]
                value shouldBe expected
                count += 1
            }

            expect(false); expect(true)
            repeat(27) { expect(false) }
            repeat(15) { expect(true); expect(false); }
            repeat(5) { expect(false) }
            repeat(9) { expect(true); expect(false) }
            repeat(6) { expect(false) }
            repeat(9) { expect(true); expect(false); }
            println("Validated $count bits out of ${data.signal.size}!")

            data.signal.size shouldBeGreaterThan 0
            data.audio.size shouldBeGreaterThan 0
            data.video.size shouldBeGreaterThanOrEqualTo 0
        }

        test("Parse and write out show audio to disk") {
            val format = RshowFormat()
            val data = format.read(rshowFile)
            Files.write(Shared.testDir / "out.wav", data.audio)
        }

        test("Parse and write a show back out to disk") {
            val format = RshowFormat()
            val data = format.read(rshowFile)
            format.write(Files.newOutputStream(Shared.testDir / "out.rshw"), data)
        }
    }
}) {
    override fun testExecutionMode() = TestExecutionMode.Sequential
}