package com.example.diffexplainer.settings

enum class AiProvider(
    val displayName: String,
    val defaultUrl: String,
    val defaultModel: String
) {
    ANTHROPIC(
        displayName = "Anthropic (Claude)",
        defaultUrl = "https://api.anthropic.com/v1/messages",
        defaultModel = "claude-sonnet-4-6"
    ),
    OPENAI(
        displayName = "OpenAI (ChatGPT)",
        defaultUrl = "https://api.openai.com/v1/chat/completions",
        defaultModel = "gpt-4o"
    ),
    OPENAI_COMPATIBLE(
        displayName = "OpenAI-Compatible (自定义代理)",
        defaultUrl = "https://api.openai.com/v1/chat/completions",
        defaultModel = "gpt-4o"
    );

    override fun toString() = displayName

    companion object {
        fun fromKey(key: String): AiProvider =
            entries.firstOrNull { it.name == key } ?: ANTHROPIC
    }
}
