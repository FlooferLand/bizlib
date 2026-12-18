package com.flooferland.bizlib.lsp

import com.flooferland.bizlib.bits.BitChartStore
import com.flooferland.bizlib.bits.generated.BitsmapParser
import org.antlr.v4.runtime.ParserRuleContext
import org.antlr.v4.runtime.tree.ParseTree
import org.antlr.v4.runtime.tree.Trees

class Document(val tree: ParseTree, val text: String) {
    val fixtures: Map<String, String> by lazy {
        Trees.findAllRuleNodes(tree, BitsmapParser.RULE_setStmt)
            .filterIsInstance<BitsmapParser.SetStmtContext>()
            .mapNotNull { s ->
                val map = s.map().text
                s.fixture()?.ID()?.text?.let { map to it }
            }
            .toMap()
    }

    fun findFixtures(ctx: ParserRuleContext, includeOld: Boolean): List<String> =
        ctx.closest<BitsmapParser.SetStmtContext>()?.map()?.text?.let { map ->
            val result = mutableSetOf<String>()
            if (includeOld) result += BitChartStore.get("${map}_old")?.fixtures?.keys?.toList().orEmpty()
            result += BitChartStore.get(map)?.fixtures?.keys?.toList().orEmpty()
            result.toList()
        }.orEmpty()

    fun movements(map: String, includeOld: Boolean): Map<String, UShort> {
        val fixture = fixtures[map] ?: return emptyMap()
        val result = mutableMapOf<String, UShort>()
        if (includeOld) result += BitChartStore.get("${map}_old")?.fixture(fixture)?.namesToBits.orEmpty()
        result += BitChartStore.get(map)?.fixture(fixture)?.namesToBits.orEmpty()
        return result
    }
}