import com.flooferland.bizlib.bits.BitChartStore
import io.kotest.assertions.fail
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.equals.shouldEqual
import io.kotest.matchers.ints.shouldBeAtLeast
import io.kotest.matchers.shouldNotBe

class BitchartTest : FunSpec({
    context("Bit charts") {
        // Takes around 1.8 seconds rn
        var start = 0L
        beforeSpec { start = System.currentTimeMillis() }
        afterSpec {
            val diff = System.currentTimeMillis() - start
            println("Took ${diff.toDouble() / 1000.0} seconds")
        }

        for (id in CompiledBitcharts.ids) {
            test("Load and cache $id") {
                BitChartStore.init(id)
                println("Loaded chart '$id'")

                val chart = BitChartStore.get(id)
                if (chart != null) {
                    requireNotNull(chart.fixtures)
                    chart.bits.size shouldBeAtLeast 1
                    chart.fixtures.size shouldBeAtLeast 1
                    for (fixture in chart.fixtures.values) {
                        fixture.bitsToNames.size shouldBeAtLeast 1
                        fixture.bitsToNames.size shouldEqual fixture.namesToBits.size
                        fixture.bitsToNames.size shouldEqual fixture.namedBits.size
                    }
                } else {
                    fail("Chart $id should not be null")
                }

                val old = BitChartStore.loaded.any { it.endsWith("_old") } || BitChartStore.has("${id}_old")
                if (old) fail("Old charts should not be registered as charts!")
                BitChartStore.get(id)?.hashCode() shouldNotBe BitChartStore.getOld(id).hashCode()
            }
        }
    }
})