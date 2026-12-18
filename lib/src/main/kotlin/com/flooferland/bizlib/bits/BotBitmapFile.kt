package com.flooferland.bizlib.bits

import com.flooferland.bizlib.ChartId
import com.flooferland.bizlib.FixtureName

data class BotBitmapFile(
    val fixture: MutableMap<ChartId, FixtureName>,
    val settings: Map<String, Any>,
    val bits: Map<ChartId, MutableMap<UShort, BitMappingData>>
)
