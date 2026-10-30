package com.zhishiku.module.llm.client;

/**
 * 模型回复
 */
public record LlmResponse(String text, int inputTokens, int outputTokens, String finishReason) {

    /** 是否因为达到最大输出长度被截断 */
    public boolean truncated() {
        return finishReason != null && (finishReason.equals("length") || finishReason.equals("max_tokens")
                || finishReason.equals("max_output_tokens"));
    }
}
