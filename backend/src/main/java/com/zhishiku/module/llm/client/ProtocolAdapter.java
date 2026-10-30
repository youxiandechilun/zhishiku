package com.zhishiku.module.llm.client;

import com.fasterxml.jackson.databind.JsonNode;

import java.net.http.HttpRequest;
import java.util.List;

/**
 * 接口协议适配器：新增协议时实现此接口并注册为 Spring Bean
 */
public interface ProtocolAdapter {

    /** chat / responses / anthropic */
    String protocol();

    HttpRequest buildChat(LlmConnection conn, LlmRequest request, Compat compat);

    LlmResponse parseChat(JsonNode body);
    default JsonNode parseTransport(String body) { return com.zhishiku.common.util.JsonUtils.parse(body); }

    HttpRequest buildListModels(LlmConnection conn);

    List<RemoteModel> parseListModels(JsonNode body);

    /** 该协议是否能携带音频 */
    default boolean supportsAudioInput() {
        return true;
    }

    /**
     * 兼容开关：部分新模型不接受 max_tokens / temperature，
     * 第一次被拒后由 {@link LlmClient} 自动切换并缓存
     */
    record Compat(boolean useMaxCompletionTokens, boolean omitTemperature) {
        public static final Compat DEFAULT = new Compat(false, false);

        public Compat withMaxCompletionTokens() {
            return new Compat(true, omitTemperature);
        }

        public Compat withoutTemperature() {
            return new Compat(useMaxCompletionTokens, true);
        }
    }
}
