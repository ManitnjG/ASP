package com.example.core.protocol

import com.example.core.model.McpToolSpec

object McpRegistry {
    val tools: List<McpToolSpec> = listOf(
        McpToolSpec(
            name = "freefall_watch_screen",
            description = "Return the latest privacy-redacted screen snapshot metadata and accessible UI nodes.",
            inputSchemaSummary = "{ include_nodes: boolean, max_width: integer }",
            safetyGated = false
        ),
        McpToolSpec(
            name = "freefall_plan_task",
            description = "Run the two-model Planner and Decision engine for a natural-language goal.",
            inputSchemaSummary = "{ goal: string, mode: 'guide'|'dry_run'|'background'|'drive' }",
            safetyGated = true
        ),
        McpToolSpec(
            name = "freefall_execute_command",
            description = "Validate and execute a single Freefall grammar command through the Safety Gate.",
            inputSchemaSummary = "{ command: string, mode: string }",
            safetyGated = true
        ),
        McpToolSpec(
            name = "freefall_emergency_stop",
            description = "Cancel all active plans, drain queued actions, and halt TTS immediately.",
            inputSchemaSummary = "{ reason: string }",
            safetyGated = false
        ),
        McpToolSpec(
            name = "freefall_get_readiness",
            description = "Inspect permissions, provider health, frame savings, and active execution mode.",
            inputSchemaSummary = "{}",
            safetyGated = false
        )
    )
}
