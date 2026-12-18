package com.flooferland.bizlib.bits

object BitUtils {
    /** To convert from/to bottom and top drawer bits, this is added to them */
    const val NEXT_DRAWER: UShort = 150u
    const val DRAWER_MAX: UShort = 300u

    private val drawerBit = Regex("""(\d+)(td|bd)""")

    fun parseBitId(text: String): UShort? {
        val match = drawerBit.matchEntire(text) ?: return text.toUShortOrNull()
        val num = match.groupValues[1].toUShortOrNull() ?: return null
        return if (match.groupValues[2] == "bd") (num + NEXT_DRAWER).toUShort() else num
    }
}