package com.example.diffexplainer.ai

import com.example.diffexplainer.settings.AiProvider
import com.fasterxml.jackson.databind.ObjectMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

data class DiffExplanation(
    val summary: String,
    val keyChanges: List<String>,
    val riskAnalysis: List<String>
)

object ClaudeApiClient {

    private val httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(30))
        .build()

    private val mapper: ObjectMapper = ObjectMapper()

    fun explain(
        diffContent: String,
        apiKey: String,
        apiUrl: String,
        model: String,
        provider: AiProvider
    ): DiffExplanation {
        val prompt = buildPrompt(diffContent)
        val requestBody = buildRequestBody(prompt, model, provider)

        val requestBuilder = HttpRequest.newBuilder()
            .uri(URI.create(apiUrl))
            .timeout(Duration.ofSeconds(60))
            .header("Content-Type", "application/json")

        // 不同厂商鉴权头格式不同
        when (provider) {
            AiProvider.ANTHROPIC -> {
                requestBuilder
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", "2023-06-01")
            }
            AiProvider.OPENAI, AiProvider.OPENAI_COMPATIBLE -> {
                requestBuilder.header("Authorization", "Bearer $apiKey")
            }
        }

        val request = requestBuilder
            .POST(HttpRequest.BodyPublishers.ofString(requestBody))
            .build()

        val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())

        if (response.statusCode() != 200) {
            throw RuntimeException("API request failed (HTTP ${response.statusCode()}): ${response.body().take(300)}")
        }

        return parseResponse(response.body(), provider)
    }

    private fun buildPrompt(diffContent: String): String = """
You are a code review assistant. Analyze the following code changes and respond with a JSON object containing exactly these three fields:

- "summary": a 2-3 sentence plain-English overview of what changed and why
- "keyChanges": an array of strings, each describing one important modification (5-10 items)
- "riskAnalysis": an array of strings, each describing a potential issue, breaking change, or area needing review (empty array if none)

The changes are in unified diff format: lines starting with "-" were removed, lines starting with "+" were added, lines starting with " " are unchanged context.

Respond with ONLY valid JSON, no markdown code blocks, no extra text.

Example: {"summary":"...","keyChanges":["...","..."],"riskAnalysis":["...","..."]}

Diff:
${diffContent.take(8000)}
""".trimIndent()

    private fun buildRequestBody(prompt: String, model: String, provider: AiProvider): String {
        val messages = listOf(mapOf("role" to "user", "content" to prompt))
        val body = when (provider) {
            AiProvider.ANTHROPIC -> mapOf(
                "model" to model,
                "max_tokens" to 1024,
                "messages" to messages
            )
            AiProvider.OPENAI, AiProvider.OPENAI_COMPATIBLE -> mapOf(
                "model" to model,
                "messages" to messages
            )
        }
        return mapper.writeValueAsString(body)
    }

    private fun parseResponse(responseBody: String, provider: AiProvider): DiffExplanation {
        val root = mapper.readTree(responseBody)

        // Anthropic error: {"type":"error","error":{"message":"..."}}
        if (root.path("type").asText() == "error") {
            val msg = root.path("error").path("message").asText("unknown error")
            throw RuntimeException("API error: $msg")
        }

        // Proxy/gateway error: {"code":-1,"msg":"..."}
        if (root.has("code") && root.has("msg") && !root.has("content") && !root.has("choices")) {
            val msg = root.path("msg").asText("unknown proxy error")
            throw RuntimeException("Gateway error (code ${root.path("code").asInt()}): $msg")
        }

        val rawText = when (provider) {
            AiProvider.ANTHROPIC -> {
                // {"content":[{"type":"text","text":"..."}]}
                val contentArray = root.path("content")
                if (!contentArray.isArray || contentArray.isEmpty) {
                    throw RuntimeException("Anthropic response missing content array.\nResponse: ${responseBody.take(300)}")
                }
                var text: String? = null
                for (i in 0 until contentArray.size()) {
                    val node = contentArray.get(i)
                    if (node.path("type").asText() == "text") {
                        text = node.path("text").asText()
                        break
                    }
                }
                text ?: throw RuntimeException("No text block in Anthropic response.\nResponse: ${responseBody.take(300)}")
            }
            AiProvider.OPENAI, AiProvider.OPENAI_COMPATIBLE -> {
                // {"choices":[{"message":{"content":"..."}}]}
                val choices = root.path("choices")
                if (!choices.isArray || choices.isEmpty) {
                    throw RuntimeException("OpenAI response missing choices array.\nResponse: ${responseBody.take(300)}")
                }
                choices.get(0).path("message").path("content").asText().also {
                    if (it.isBlank()) throw RuntimeException("Empty content in OpenAI response.\nResponse: ${responseBody.take(300)}")
                }
            }
        }

        val text = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val json = mapper.readTree(text)

        // If none of the expected fields are present, the model returned an unexpected format
        if (!json.has("summary") && !json.has("keyChanges") && !json.has("riskAnalysis")) {
            throw RuntimeException("Model returned unexpected JSON format.\nRaw: ${text.take(400)}")
        }

        val summary = json.path("summary").asText("(no summary)")
        val keyChanges = json.path("keyChanges").map { it.asText() }.ifEmpty {
            listOf("(no key changes listed)")
        }
        val riskAnalysis = json.path("riskAnalysis").map { it.asText() }

        return DiffExplanation(summary = summary, keyChanges = keyChanges, riskAnalysis = riskAnalysis)
    }
}
