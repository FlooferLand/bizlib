package com.flooferland.bizlib.bits

import com.flooferland.bizlib.ChartId
import com.flooferland.bizlib.FixtureName
import com.flooferland.bizlib.types.Fixture
import com.flooferland.bizlib.types.FixtureMovements
import com.flooferland.bizlib.types.NamedBit
import java.util.SortedMap
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlin.collections.mutableMapOf

object BitChartStore {
    private val charts = mutableMapOf<ChartId, Data>()

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json { allowTrailingComma = true }

    data class Data(
        val fixtures: Map<FixtureName, Fixture>?,
        val bits: Map<UShort, FixtureMovements>,
        val variants: Map<String, Data>
    ) {
        fun fixture(id: FixtureName) = fixtures?.get(id)
    }

    val folder get() = "bitmaps"
    fun getPath(id: ChartId) = "$folder/$id.json"

    fun get(id: ChartId): Data? {
        return charts[id]
    }

    @Throws(Exception::class)
    fun load(id: ChartId) {
        val text = this::class.java.classLoader.getResource(getPath(id))?.readText() ?: error("Failed to find chart ID '$id'")
        val json = json.decodeFromString<Map<String, UShort>>(text)
        charts[id] = parse(id, json)
    }

    private fun parse(id: ChartId, json: Map<String, UShort>): Data {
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
            variants = mutableMapOf()
        )
    }
}