package com.flooferland.bizlib.types

import com.flooferland.bizlib.FixtureName

data class FixtureMovements(
    val fixture: FixtureName,
    var movements: Set<String>
)
