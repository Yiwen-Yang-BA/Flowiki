package com.feng.suixinji.ai

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiAgentProtocolTest {
    @Test
    fun `OpenAI stream accumulates interleaved tool call fragments by index`() {
        val accumulator = OpenAiAgentStreamAccumulator()

        accumulator.accept(
            json(
                """{
                    "choices":[{"delta":{
                        "reasoning_content":"check sources",
                        "content":"I will look. ",
                        "tool_calls":[
                            {"index":0,"id":"call_search","type":"function","function":{"name":"local_web_search","arguments":"{\"query\":\"And"}},
                            {"index":1,"id":"call_fetch","type":"function","function":{"name":"local_web_fetch","arguments":"{\"sourceIds\":[\"S1"}}
                        ]
                    }}]
                }""",
            ),
        )
        accumulator.accept(
            json(
                """{
                    "choices":[{"delta":{"tool_calls":[
                        {"index":1,"function":{"arguments":"\"]}"}},
                        {"index":0,"function":{"arguments":"roidX\"}"}}
                    ]},"finish_reason":"tool_calls"}]
                }""",
            ),
        )

        val turn = accumulator.build()
        assertEquals("I will look. ", turn.text)
        assertEquals("tool_calls", turn.stopReason)
        assertEquals(2, turn.toolCalls.size)
        assertEquals("call_search", turn.toolCalls[0].id)
        assertEquals("local_web_search", turn.toolCalls[0].name)
        assertEquals("{\"query\":\"AndroidX\"}", turn.toolCalls[0].argumentsJson)
        assertEquals("{\"sourceIds\":[\"S1\"]}", turn.toolCalls[1].argumentsJson)
        assertEquals(
            "check sources",
            turn.assistantMessage.blocks.filterIsInstance<AiAgentBlock.OpenAiReasoning>().single().text,
        )
    }

    @Test
    fun `OpenAI messages preserve assistant tool calls and bind tool results`() {
        val call = AiToolCall("call_1", "local_web_search", "{\"query\":\"Ink API\"}")
        val messages = listOf(
            AiAgentMessage.user("Find the current docs"),
            AiAgentMessage(
                AiAgentRole.ASSISTANT,
                listOf(AiAgentBlock.Text("Searching"), AiAgentBlock.ToolUse(call)),
            ),
            AiAgentMessage(
                AiAgentRole.TOOL,
                listOf(AiAgentBlock.ToolResult("call_1", "{\"sources\":[]}")),
            ),
        )

        val encoded = AiAgentProtocolCodec.openAiMessages("system", messages)
        assertEquals("system", encoded.getJSONObject(0).getString("role"))
        val assistant = encoded.getJSONObject(2)
        assertEquals("call_1", assistant.getJSONArray("tool_calls").getJSONObject(0).getString("id"))
        assertEquals("Searching", assistant.getString("content"))
        val result = encoded.getJSONObject(3)
        assertEquals("tool", result.getString("role"))
        assertEquals("call_1", result.getString("tool_call_id"))
    }

    @Test
    fun `Anthropic stream preserves thinking signature redaction and tool input`() {
        val accumulator = AnthropicAgentStreamAccumulator()
        accumulator.accept(
            "content_block_start",
            json("""{"type":"content_block_start","index":0,"content_block":{"type":"thinking","thinking":"","signature":""}}"""),
        )
        accumulator.accept(
            "content_block_delta",
            json("""{"type":"content_block_delta","index":0,"delta":{"type":"thinking_delta","thinking":"Need evidence"}}"""),
        )
        accumulator.accept(
            "content_block_delta",
            json("""{"type":"content_block_delta","index":0,"delta":{"type":"signature_delta","signature":"opaque-signature"}}"""),
        )
        accumulator.accept(
            "content_block_start",
            json("""{"type":"content_block_start","index":1,"content_block":{"type":"redacted_thinking","data":"opaque-redacted"}}"""),
        )
        accumulator.accept(
            "content_block_start",
            json("""{"type":"content_block_start","index":2,"content_block":{"type":"tool_use","id":"toolu_1","name":"local_web_search","input":{}}}"""),
        )
        accumulator.accept(
            "content_block_delta",
            json("""{"type":"content_block_delta","index":2,"delta":{"type":"input_json_delta","partial_json":"{\"query\":"}}"""),
        )
        accumulator.accept(
            "content_block_delta",
            json("""{"type":"content_block_delta","index":2,"delta":{"type":"input_json_delta","partial_json":"\"Compose Ink\"}"}}"""),
        )
        accumulator.accept(
            "message_delta",
            json("""{"type":"message_delta","delta":{"stop_reason":"tool_use"}}"""),
        )

        val turn = accumulator.build()
        val thinking = turn.assistantMessage.blocks.filterIsInstance<AiAgentBlock.AnthropicThinking>().single()
        assertEquals("Need evidence", thinking.thinking)
        assertEquals("opaque-signature", thinking.signature)
        assertEquals(
            "opaque-redacted",
            turn.assistantMessage.blocks.filterIsInstance<AiAgentBlock.AnthropicRedactedThinking>().single().data,
        )
        assertEquals("tool_use", turn.stopReason)
        assertEquals("{\"query\":\"Compose Ink\"}", turn.toolCalls.single().argumentsJson)
    }

    @Test
    fun `Anthropic follow-up round trips thinking and formats tool results as user blocks`() {
        val call = AiToolCall("toolu_1", "local_web_fetch", "{\"sourceIds\":[\"S1\"]}")
        val messages = listOf(
            AiAgentMessage.user("Read it"),
            AiAgentMessage(
                AiAgentRole.ASSISTANT,
                listOf(
                    AiAgentBlock.AnthropicThinking("Need the page", "signed-thinking"),
                    AiAgentBlock.AnthropicRedactedThinking("encrypted"),
                    AiAgentBlock.ToolUse(call),
                ),
            ),
            AiAgentMessage(
                AiAgentRole.TOOL,
                listOf(AiAgentBlock.ToolResult("toolu_1", "fetch failed", isError = true)),
            ),
        )

        val encoded = AiAgentProtocolCodec.anthropicMessages(messages)
        val assistantContent = encoded.getJSONObject(1).getJSONArray("content")
        assertEquals("signed-thinking", assistantContent.getJSONObject(0).getString("signature"))
        assertEquals("redacted_thinking", assistantContent.getJSONObject(1).getString("type"))
        assertEquals("toolu_1", assistantContent.getJSONObject(2).getString("id"))
        val toolResult = encoded.getJSONObject(2).getJSONArray("content").getJSONObject(0)
        assertEquals("user", encoded.getJSONObject(2).getString("role"))
        assertEquals("toolu_1", toolResult.getString("tool_use_id"))
        assertTrue(toolResult.getBoolean("is_error"))
    }

    @Test
    fun `tool definitions use protocol-specific schema keys and optional strictness`() {
        val definitions = listOf(
            AiToolDefinition(
                name = "local_web_search",
                description = "Search selected local engines",
                parametersJson = """{"type":"object","properties":{"query":{"type":"string"}},"required":["query"]}""",
                strict = true,
            ),
        )
        AiAgentProtocolCodec.validateTools(definitions)

        val openAiFunction = AiAgentProtocolCodec.openAiTools(definitions)
            .getJSONObject(0)
            .getJSONObject("function")
        assertTrue(openAiFunction.has("parameters"))
        assertTrue(openAiFunction.getBoolean("strict"))

        val anthropicTool = AiAgentProtocolCodec.anthropicTools(definitions).getJSONObject(0)
        assertTrue(anthropicTool.has("input_schema"))
        assertFalse(anthropicTool.has("parameters"))
        assertTrue(anthropicTool.getBoolean("strict"))
    }

    private fun json(value: String): JSONObject = JSONObject(value)
}
