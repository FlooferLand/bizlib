package com.flooferland.bizlib.bits

import com.flooferland.bizlib.ChartId
import com.flooferland.bizlib.FixtureName
import com.flooferland.bizlib.types.Fixture
import com.flooferland.bizlib.types.FixtureMovements
import com.flooferland.bizlib.types.NamedBit
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlin.collections.mutableMapOf

object BitChartStore {
    private val charts = mutableMapOf<ChartId, Data>()
    var loaded = setOf<ChartId>()
        private set

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json { allowTrailingComma = true }

    data class Data(
        val fixtures: Map<FixtureName, Fixture>?,
        val bits: Map<UShort, FixtureMovements>,
        val variants: Map<String, Data>,
        val old: Data?
    ) {
        fun fixture(id: FixtureName) = fixtures?.get(id)
    }

    val folder get() = "bitcharts"
    fun getPath(id: ChartId) = "$folder/$id.json"

    fun has(id: ChartId): Boolean {
        return id in charts
    }

    fun get(id: ChartId): Data? {
        return charts[id]
    }

    fun getOld(id: ChartId): Data? {
        return get(id)?.old
    }

    @Throws(Exception::class)
    fun init(id: ChartId) {
        val variants = CompiledBitcharts.variants[id].orEmpty().associateWith { load("${id}_${it}") }
        val data = load(id, variants)
        charts[id] = data
        loaded += id
    }

    @Throws(Exception::class)
    private fun load(id: ChartId, variants: Map<String, Data> = emptyMap()): Data {
        val text = this::class.java.classLoader.getResource(getPath(id))?.readText() ?: error("Failed to find chart ID '$id'")
        val json = json.decodeFromString<Map<String, UShort>>(text)
        return parse(id, json, variants)
    }

    private fun parse(id: ChartId, json: Map<String, UShort>, variants: Map<String, Data> = emptyMap()): Data {
        val fixtures = mutableMapOf<FixtureName, Fixture>()
        val bits = sortedMapOf<UShort, FixtureMovements>()

        for ((key, bit) in json) {
            val key = key.split('.', limit = 2)
            if (key.size < 2) continue
            val (fixtureId, movementId) = key

            val namedBit = NamedBit(movementId, bit)

            val fixture = fixtures.getOrPut(fixtureId) { Fixture() }
            fixture.namedBits += namedBit
            fixture.namesToBits[movementId] = bit
            fixture.bitsToNames[bit] = movementId

            val movements = bits.getOrPut(bit) { FixtureMovements(fixtureId, mutableSetOf()) }
            movements.movements += movementId
        }

        return Data(
            fixtures = fixtures,
            bits = bits,
            variants = variants.filter { it.key != "old" },
            old = variants.entries.firstOrNull { it.key == "old" }?.value
        )
    }
}