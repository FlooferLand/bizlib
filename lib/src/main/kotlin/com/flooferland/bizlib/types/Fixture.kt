package com.flooferland.bizlib.types

import com.flooferland.bizlib.MovementName

data class Fixture(
    val namedBits: MutableSet<NamedBit> = mutableSetOf(),
    val namesToBits: MutableMap<MovementName, UShort> = mutableMapOf(),
    val bitsToNames: MutableMap<UShort, MovementName> = mutableMapOf()
)
