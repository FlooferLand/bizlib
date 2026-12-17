import com.flooferland.bizlib.bits.BitUtils
import io.kotest.assertions.fail
import io.kotest.core.spec.style.FunSpec

class BitchartTest : FunSpec({
    context("Bit charts") {
        for (id in CompiledBitmaps.ids) {
            val chart = BitUtils.readBitmap(id, recache = true)
            if (BitUtils.lastError != null) {
                fail("Chart $id failed due to: ${BitUtils.lastError}")
            } else if (chart == null) {
                fail("Chart $id should not be null")
            }
        }
    }
})