package com.example.core.protocol

import com.example.core.model.AgentCommand
import com.example.core.model.GlobalActionType
import com.example.core.model.RiskCategory
import com.example.core.model.ScrollDirection

sealed interface ParseResult {
    data class Ok(val command: AgentCommand) : ParseResult
    data class Error(val raw: String, val reason: String) : ParseResult
}

object CommandParser {
    private val keyValueRegex = Regex("""([a-zA-Z0-9_]+)\s*=\s*(?:"((?:\\.|[^"\\])*)"|([^\s]+))""")

    fun parseLine(rawLine: String): ParseResult {
        val line = rawLine.trim().removePrefix("- ").removePrefix("* ").trim()
        if (line.isEmpty() || line.startsWith("#")) {
            return ParseResult.Error(rawLine, "Empty or comment line")
        }
        val firstSpace = line.indexOf(' ')
        val verb = (if (firstSpace == -1) line else line.substring(0, firstSpace)).uppercase()
        val argsString = if (firstSpace == -1) "" else line.substring(firstSpace + 1)
        val args = parseArgs(argsString)

        return when (verb) {
            "TAP" -> {
                val x = args["x"]?.toFloatOrNull()
                val y = args["y"]?.toFloatOrNull()
                if (x == null || y == null || x < 0f || y < 0f) {
                    ParseResult.Error(line, "TAP requires non-negative x and y coordinates.")
                } else {
                    ParseResult.Ok(AgentCommand.Tap(x, y, args["label"].orEmpty(), line))
                }
            }
            "LONG_PRESS" -> {
                val x = args["x"]?.toFloatOrNull()
                val y = args["y"]?.toFloatOrNull()
                val duration = (args["duration_ms"]?.toLongOrNull() ?: 700L).coerceIn(200L, 5000L)
                if (x == null || y == null || x < 0f || y < 0f) {
                    ParseResult.Error(line, "LONG_PRESS requires non-negative x and y coordinates.")
                } else {
                    ParseResult.Ok(AgentCommand.LongPress(x, y, duration, args["label"].orEmpty(), line))
                }
            }
            "SCROLL" -> {
                val dir = when (args["direction"]?.lowercase()) {
                    "up" -> ScrollDirection.UP
                    "down", null -> ScrollDirection.DOWN
                    else -> return ParseResult.Error(line, "SCROLL direction must be up or down.")
                }
                val amount = (args["amount"]?.toFloatOrNull() ?: 0.6f).coerceIn(0.1f, 1.0f)
                ParseResult.Ok(AgentCommand.Scroll(dir, amount, line))
            }
            "SWIPE" -> {
                val x1 = args["x1"]?.toFloatOrNull()
                val y1 = args["y1"]?.toFloatOrNull()
                val x2 = args["x2"]?.toFloatOrNull()
                val y2 = args["y2"]?.toFloatOrNull()
                val dur = (args["duration_ms"]?.toLongOrNull() ?: 320L).coerceIn(100L, 3000L)
                if (x1 == null || y1 == null || x2 == null || y2 == null) {
                    ParseResult.Error(line, "SWIPE requires x1, y1, x2, y2.")
                } else {
                    ParseResult.Ok(AgentCommand.Swipe(x1, y1, x2, y2, dur, line))
                }
            }
            "DRAG" -> {
                val x1 = args["x1"]?.toFloatOrNull()
                val y1 = args["y1"]?.toFloatOrNull()
                val x2 = args["x2"]?.toFloatOrNull()
                val y2 = args["y2"]?.toFloatOrNull()
                val dur = (args["duration_ms"]?.toLongOrNull() ?: 500L).coerceIn(150L, 4000L)
                if (x1 == null || y1 == null || x2 == null || y2 == null) {
                    ParseResult.Error(line, "DRAG requires x1, y1, x2, y2.")
                } else {
                    ParseResult.Ok(AgentCommand.Drag(x1, y1, x2, y2, dur, line))
                }
            }
            "TYPE" -> {
                val text = args["text"]
                if (text == null) {
                    ParseResult.Error(line, "TYPE requires text=\"...\".")
                } else {
                    val sensitive = args["sensitive"]?.toBooleanStrictOrNull() ?: false
                    ParseResult.Ok(AgentCommand.TypeText(text, args["field"].orEmpty(), sensitive, line))
                }
            }
            "FIND_TEXT" -> {
                val q = args["query"]?.takeIf { it.isNotBlank() }
                    ?: return ParseResult.Error(line, "FIND_TEXT requires non-empty query.")
                ParseResult.Ok(AgentCommand.FindText(q, line))
            }
            "FIND_DESC" -> {
                val q = args["query"]?.takeIf { it.isNotBlank() }
                    ?: return ParseResult.Error(line, "FIND_DESC requires non-empty query.")
                ParseResult.Ok(AgentCommand.FindDesc(q, line))
            }
            "FOCUS" -> {
                val label = args["label"]?.takeIf { it.isNotBlank() }
                    ?: return ParseResult.Error(line, "FOCUS requires non-empty label.")
                ParseResult.Ok(AgentCommand.Focus(label, line))
            }
            "READ_TREE" -> ParseResult.Ok(AgentCommand.ReadTree(line))
            "GLOBAL" -> {
                val action = when (args["action"]?.uppercase()) {
                    "BACK" -> GlobalActionType.BACK
                    "HOME" -> GlobalActionType.HOME
                    "RECENTS", "RECENT" -> GlobalActionType.RECENTS
                    else -> return ParseResult.Error(line, "GLOBAL action must be BACK, HOME, or RECENTS.")
                }
                ParseResult.Ok(AgentCommand.GlobalAction(action, line))
            }
            "WAIT" -> {
                val ms = (args["ms"]?.toLongOrNull() ?: 500L).coerceIn(50L, 10_000L)
                ParseResult.Ok(AgentCommand.Wait(ms, line))
            }
            "ASK" -> {
                val q = args["question"]?.takeIf { it.isNotBlank() }
                    ?: return ParseResult.Error(line, "ASK requires non-empty question.")
                val risk = args["risk"]?.uppercase()?.let { name ->
                    RiskCategory.entries.firstOrNull { it.name == name }
                } ?: RiskCategory.IRREVERSIBLE
                ParseResult.Ok(AgentCommand.AskConfirm(q, risk, line))
            }
            "GUIDE" -> {
                val msg = args["message"]?.takeIf { it.isNotBlank() }
                    ?: return ParseResult.Error(line, "GUIDE requires non-empty message.")
                ParseResult.Ok(AgentCommand.Guide(msg, line))
            }
            "DONE" -> {
                val summary = args["summary"] ?: args["message"] ?: "Completed."
                ParseResult.Ok(AgentCommand.Done(summary, line))
            }
            else -> ParseResult.Error(line, "Unknown command verb: $verb")
        }
    }

    fun parseScript(block: String): List<ParseResult> =
        block.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("```") }
            .map { parseLine(it) }
            .toList()

    private fun parseArgs(argsString: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        keyValueRegex.findAll(argsString).forEach { match ->
            val key = match.groupValues[1].lowercase()
            val quoted = match.groups[2]?.value
            val bare = match.groups[3]?.value
            val value = quoted?.replace("\\\"", "\"")?.replace("\\\\", "\\") ?: bare.orEmpty()
            map[key] = value
        }
        return map
    }
}
