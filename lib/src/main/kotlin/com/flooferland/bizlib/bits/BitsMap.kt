package com.flooferland.bizlib.bits

import com.flooferland.bizlib.FixtureName
import com.flooferland.bizlib.ChartId
import com.flooferland.bizlib.bits.generated.BitsmapBaseVisitor
import com.flooferland.bizlib.bits.generated.BitsmapLexer
import com.flooferland.bizlib.bits.generated.BitsmapParser
import com.flooferland.bizlib.position
import org.antlr.v4.runtime.*
import org.antlr.v4.runtime.tree.ParseTree
import java.io.InputStream

// TODO: Add thorough error throwing to tell the user why something doesn't work

// TODO: Burn this class in the darkest pits

/** NOTE: Constructor will throw an exception if failed parsing */
class BitsMap {
    var bitmapFile: BotBitmapFile? = null
    var fixtureMap = mutableMapOf<ChartId, FixtureName>()

    var errorCallback: (message: LogMessage) -> Unit = { message ->
        System.err.println("[Bizlib] ERR: $message")
    }
    var warnHandler: (message: LogMessage) -> Unit = { message ->
        System.err.println("[Bizlib] WARN: $message")
    }

    enum class Severity { Error, Warning }

    data class LogMessage(val text: String, var position: Pos? = null, var context: String? = null, val severity: Severity = Severity.Error) {
        data class Point(val line: Int, val column: Int)
        data class Pos(val start: Point, val end: Point) {
            override fun toString() = "line ${start.line}, column ${start.column}"
            fun contextAround(raw: String): String {
                val lines = raw.lines()
                val first = (start.line - 2).coerceAtLeast(1)
                val last = (end.line + 1).coerceAtMost(lines.size)
                val width = last.toString().length
                return buildString {
                    for (i in first..last) {
                        appendLine("${i.toString().padStart(width)} | ${lines[i - 1]}")
                        if (i in start.line..end.line) {
                            val from = if (i == start.line) start.column else 0
                            val to = if (i == end.line) end.column else lines[i - 1].length
                            appendLine(" ".repeat(width) + " | " + " ".repeat(from) + "^".repeat((to - from).coerceAtLeast(1)))
                        }
                    }
                }.trimEnd()
            }
        }
        override fun toString(): String {
            var message = text
            if (position != null) message += " ($position)"
            if (context != null) message += "\n$context"
            return message
        }
    }

    data class Analysis(val tree: ParseTree, val messages: List<LogMessage>)

    inner class Visitor(val raw: String, private val messages: MutableList<LogMessage>) : BitsmapBaseVisitor<Unit>() {
        private val bitmaps = mutableMapOf<ChartId, BitChartStore.Data>()
        private val oldBitmaps = mutableMapOf<ChartId, BitChartStore.Data>()
        private val bitMovements = mutableMapOf<ChartId, MutableMap<UShort, BitMappingData>>()
        private var version: UShort = 0u

        override fun defaultResult() = Unit

        private fun addError(ctx: ParserRuleContext, text: String) = addLog(ctx, text, Severity.Error)
        private fun addWarn(ctx: ParserRuleContext, text: String) = addLog(ctx, text, Severity.Warning)
        private fun addLog(ctx: ParserRuleContext, text: String, severity: Severity) {
            val message = LogMessage(text, severity = severity)
            ctx.position?.let { pos ->
                val at = LogMessage.Pos(LogMessage.Point(pos.start.line, pos.start.column), LogMessage.Point(pos.end.line, pos.end.column))
                message.position = at
            }
            messages += message
        }

        private fun fail(ctx: ParserRuleContext, message: String) = addError(ctx, message)

        override fun visitPrepFields(ctx: BitsmapParser.PrepFieldsContext) {
            ctx.versionPrep()?.let { versionPrep ->
                version = versionPrep.INTEGER().text.toUShortOrNull() ?: version
            }
            super.visitPrepFields(ctx)
        }

        override fun visitSetStmt(ctx: BitsmapParser.SetStmtContext) {
            val chartId = ctx.map().text

            BitChartStore.get(chartId)?.let { bitmaps[chartId] = it }
            BitChartStore.getOld(chartId)?.let { oldBitmaps[chartId] = it }

            if (chartId !in bitmaps && chartId !in oldBitmaps)
                addWarn(ctx.map(), "Unknown map '$chartId'. (Available: ${BitChartStore.loaded.joinToString()}")

            ctx.fixture()?.let { fixture ->
                val fixtureName = fixture.ID().text
                val current = bitmaps[chartId]?.fixtures?.keys.orEmpty()
                val legacy = oldBitmaps[chartId]?.fixtures?.keys.orEmpty()
                when {
                    fixtureName in current || (current + legacy).isEmpty() -> Unit
                    fixtureName in legacy -> addWarn(fixture, "Fixture '$fixtureName' only exists in the old bitmap. Please migrate to the new fixture names.")
                    else -> {
                        var text = "Unknown fixture '$fixtureName'."
                        text += " Expected one of: ${current.joinToString()}."
                        addWarn(fixture, text)
                    }
                }
                fixtureMap[chartId] = fixtureName
            }
            super.visitSetStmt(ctx)
        }

        override fun visitBitStmt(ctx: BitsmapParser.BitStmtContext) {
            val rotates = mutableListOf<RotateCommand>()
            val moves = mutableListOf<MoveCommand>()
            val scales = mutableListOf<ScaleCommand>()
            val anim = mutableListOf<AnimCommand>()

            var flow: FlowCommand? = null
            var oldFlow: OldFlowCommand? = null

            var type: MoveType = MoveType.Default
            var hold: BooleanType = BooleanType.defaultNo()
            var wiggleMul = 1.0

            val seen = mutableSetOf<String>()
            fun checkDuplicate(ctx: ParserRuleContext, text: String) {
                if (!seen.add(text)) addWarn(ctx, "Duplicate '$text', this might replace the earlier ones")
            }

            for (field in ctx.bitField()) {
                when {
                    field.flowField() != null -> {
                        val flowCtx = field.flowField()!!
                        val new = flowCtx.params()
                        val old = flowCtx.oldFlowFieldParams()
                        if (new != null) {
                            if (flow == null) flow = FlowCommand()
                            val params = FlowParams().apply { fill(flowCtx, new, ::fail) }
                            params.target.value?.let { checkDuplicate(flowCtx, "flow $it") }
                            when (params.target.value) {
                                "speed" -> {
                                    flow.flowIn = params.valueIn.value
                                    flow.flowOut = params.valueOut.value
                                }
                                "accel" -> {
                                    flow.gravityIn = params.valueIn.value
                                    flow.gravityOut = params.valueOut.value
                                }
                                "smash" -> {
                                    flow.smashIn = params.valueIn.value
                                    flow.smashOut = params.valueOut.value
                                }
                                "smash_speed" -> {
                                    flow.smashInSpeed = params.valueIn.value
                                    flow.smashOutSpeed = params.valueOut.value
                                }
                                else -> fail(flowCtx, "Unknown target '${params.target.value}'")
                            }
                        } else if (old != null) {
                            oldFlow = OldFlowCommand(
                                speed = old.num()?.text?.toDoubleOrNull() ?: 0.0,
                                easing = Easing.from(old.EASING()?.text ?: "")
                            )
                            addWarn(old, "You are using the old flow system, please migrate to RR Engine flows!")
                        } else {
                            addWarn(flowCtx, "You should probably specify some flows")
                        }
                    }
                    field.animField() != null -> {
                        val animValue = field.animField()!!.STRING().text.removeSurrounding("\"")
                        anim += AnimCommand(id = animValue)
                    }
                    field.rotateField() != null -> {
                        val rotate = field.rotateField()!!
                        val axes = TransformParams("rotate").apply { fill(rotate, rotate.params(), ::fail) }
                        rotates += RotateCommand(
                            bone = rotate.bone().STRING().text.removeSurrounding("\""),
                            target = Coords3(x = axes.x.value, y = axes.y.value, z = axes.z.value)
                        )
                    }
                    field.moveField() != null -> {
                        val move = field.moveField()!!
                        val axes = TransformParams("move").apply { fill(move, move.params(), ::fail) }
                        moves += MoveCommand(
                            bone = move.bone().STRING().text.removeSurrounding("\""),
                            target = Coords3(x = axes.x.value, y = axes.y.value, z = axes.z.value)
                        )
                    }
                    field.scaleField() != null -> {
                        val scale = field.scaleField()!!
                        val axes = TransformParams("scale").apply { fill(scale, scale.params(), ::fail) }
                        scales += ScaleCommand(
                            bone = scale.bone().STRING().text.removeSurrounding("\""),
                            target = Coords3(x = axes.x.value, y = axes.y.value, z = axes.z.value)
                        )
                    }
                    field.typeField() != null -> {
                        checkDuplicate(field.typeField()!!, "type")
                        type = MoveType.from(field.typeField()!!.MOVE_TYPE().text)
                    }
                    field.holdField() != null -> {
                        checkDuplicate(field.holdField()!!, "hold")
                        hold = BooleanType.from(field.holdField()!!.BOOLEAN().text)
                    }
                    field.wiggleMulField() != null -> {
                        checkDuplicate(field.wiggleMulField()!!, "wigglemul")
                        addWarn(field.wiggleMulField()!!, "wigglemul is deprecated and replaced by physics.toml")
                        wiggleMul = field.wiggleMulField()!!.num().text.toDoubleOrNull() ?: 0.0
                    }
                }
            }

            // Adding the movements
            for (mappedMovement in ctx.mappedMovement()) {
                val map = mappedMovement.map().text
                if (map != "any" && bitmaps[map] == null && oldBitmaps[map] == null) {
                    addError(mappedMovement.map(), "Unknown map '$map'.")
                }
                val mapping = BitMappingData(
                    flow = flow,
                    oldFlow = oldFlow,
                    moves = moves,
                    scales = scales,
                    rotates = rotates,
                    anim = anim,
                    type = type,
                    hold = hold,
                    wiggleMul = wiggleMul,
                    name = fixtureMap[map]
                )

                val bitCtx = mappedMovement.bit()
                val moveName = bitCtx.ID()?.text
                val moveId = BitUtils.parseBitId(bitCtx.text)
                if (moveName == null && moveId == null) {
                    addWarn(bitCtx, "No movement id found for mapping $map (please enter a valid bit ID)")
                    continue
                }
                if (moveId != null && moveId !in 1u.toUShort()..BitUtils.DRAWER_MAX) {
                    addError(bitCtx, "Bit ID '${bitCtx.text}' is out of range (1 to ${BitUtils.DRAWER_MAX}).")
                    continue
                }
                if (moveName != null) addWarn(bitCtx, "Name IDs are no longer supported. Use a bit number")

                fun add(map: ChartId, fixtureName: FixtureName? = null, extraMap: ChartId = map) {
                    val bit = moveId ?: run {
                        // Named bits
                        val fixtureName = fixtureName ?: fixtureMap[map] ?: run {
                            addError(bitCtx, "No fixture was specified for the map '${map}'. No idea what bit to map '${moveName}' to.")
                            return
                        }
                        val oldBitmapWarn = "A movement from the old bitmap was found being used for '${map}.${fixtureName}'. Please migrate your addon to use numerical bit IDs!"
                        bitmaps[map]
                            ?: oldBitmaps[map]?.also { addWarn(bitCtx, oldBitmapWarn) }
                            ?: run {
                                addError(bitCtx, "No bitmap found for '${map}'. Consider using explicit bitmaps and bit IDs instead of bit names")
                                return
                            }

                        bitmaps[map]?.fixture(fixtureName)?.namesToBits?.get(moveName)
                            ?: oldBitmaps[map]?.fixture(fixtureName)?.namesToBits?.get(moveName)?.also { addWarn(bitCtx, oldBitmapWarn) }
                            ?: run {
                                addError(bitCtx, "No move with the name '${moveName}' was found for fixture '${fixtureName}'")
                                return
                            }
                    }

                    bitMovements.getOrPut(map) { mutableMapOf() }.also { it[bit] = mapping }
                    bitMovements.getOrPut(extraMap) { mutableMapOf() }.also { it[bit] = mapping }
                }

                if (map == "any") {  // Adding all maps
                    fixtureMap.forEach { (mapKey, fixtureName) -> add(mapKey, fixtureName, extraMap = "any") }
                } else {
                    add(map)
                }
            }

            bitmapFile = BotBitmapFile(
                settings = mapOf(),
                fixture = fixtureMap,
                bits = bitMovements
            )
            super.visitBitStmt(ctx)
        }
    }

    /** Parses and checks [text], used by the lsp */
    fun analyze(text: String): Analysis {
        val messages = mutableListOf<LogMessage>()
        val errors = BitsMapErrorListener(text, messages)
        val lexer = BitsmapLexer(CharStreams.fromString(text)).apply { removeErrorListeners(); addErrorListener(errors) }
        val parser = BitsmapParser(CommonTokenStream(lexer)).apply { removeErrorListeners(); addErrorListener(errors) }
        val tree = parser.file()
        Visitor(text, messages).visit(tree)
        return Analysis(tree, messages)
    }

    /** NOTE: Will throw if failed parsing */
    fun load(stream: InputStream): BotBitmapFile {
        val text = stream.bufferedReader().use { it.readText() }

        val messages = analyze(text).messages
        messages.forEach { it.context = it.position?.contextAround(text) }

        val errors = messages.filter { it.severity == Severity.Error }
        if (errors.isNotEmpty()) error(errors.joinToString("\n"))

        return bitmapFile ?: error("Internal error: ${this::bitmapFile.name} was not filled by the end of the visitor. File may be empty?")
    }
}
