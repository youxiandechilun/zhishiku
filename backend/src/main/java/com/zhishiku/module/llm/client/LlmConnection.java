package com.zhishiku.module.llm.client;

/**
 * 调用一个模型所需的连接信息
 */
public record LlmConnection(String protocol, String baseUrl, String apiKey, String modelId,
                            int maxOutputTokens, double temperature) {

    /** 去掉末尾的 / */
    public String base() {
        String b = baseUrl.trim();
        while (b.endsWith("/")) {
            b = b.substring(0, b.length() - 1);
        }
        return b;
    }

    /**
     * OpenAI 兼容地址：只填了域名（没有路径）时自动补 /v1；
     * 填了路径（如 /api/v3、/compatible-mode/v1）则原样使用
     */
    public String openAiBase() {
        String b = base();
        String afterHost = b.replaceFirst("^https?://[^/]+", "");
        return afterHost.isEmpty() ? b + "/v1" : b;
    }

    /** Anthropic 地址：统一成不带 /v1 的根地址 */
    public String anthropicBase() {
        String b = base();
        return b.endsWith("/v1") ? b.substring(0, b.length() - 3) : b;
    }
}
