package com.zhishiku.module.llm.client.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.llm.client.LlmConnection;
import com.zhishiku.module.llm.client.LlmRequest;
import com.zhishiku.module.llm.client.LlmResponse;
import com.zhishiku.module.llm.client.RemoteModel;
import org.springframework.stereotype.Component;

import java.net.http.HttpRequest;
import java.util.ArrayList;
import java.util.List;

/**
 * Anthropic Messages：POST /v1/messages（不支持音频输入）
 */
@Component
public class AnthropicAdapter extends AbstractAdapter {

    private static final String VERSION = "2023-06-01";

    @Override
    public String protocol() {
        return "anthropic";
    }

    @Override
    public boolean supportsAudioInput() {
        return false;
    }

    @Override
    public HttpRequest buildChat(LlmConnection conn, LlmRequest req, Compat compat) {
        ObjectNode body = JsonUtils.newObject();
        body.put("model", conn.modelId());
        body.put("max_tokens", req.getMaxTokens() != null ? req.getMaxTokens() : conn.maxOutputTokens());
        if (!compat.omitTemperature()) {
            body.put("temperature", Math.min(conn.temperature(), 1.0));
        }
        if (req.getSystem() != null && !req.getSystem().isBlank()) {
            body.put("system", req.getSystem());
        }
        ArrayNode content = body.putArray("messages").addObject().put("role", "user").putArray("content");
        for (LlmRequest.Part p : req.getParts()) {
            switch (p.type()) {
                case LlmRequest.Part.TEXT -> content.addObject().put("type", "text").put("text", p.text());
                case LlmRequest.Part.IMAGE -> content.addObject().put("type", "image").putObject("source")
                        .put("type", "base64").put("media_type", p.mime()).put("data", p.data());
                default -> throw new IllegalArgumentException("Anthropic 协议不支持音频输入");
            }
        }
        return withAuth(post(conn.anthropicBase() + "/v1/messages", body), conn).build();
    }

    @Override
    public LlmResponse parseChat(JsonNode body) {
        StringBuilder sb = new StringBuilder();
        for (JsonNode c : body.path("content")) {
            if ("text".equals(c.path("type").asText())) {
                sb.append(c.path("text").asText(""));
            }
        }
        JsonNode usage = body.path("usage");
        return new LlmResponse(sb.toString(), intOf(usage, "input_tokens"), intOf(usage, "output_tokens"),
                body.path("stop_reason").asText(null));
    }

    @Override
    public HttpRequest buildListModels(LlmConnection conn) {
        return withAuth(get(conn.anthropicBase() + "/v1/models?limit=1000"), conn).build();
    }

    @Override
    public List<RemoteModel> parseListModels(JsonNode body) {
        List<RemoteModel> list = new ArrayList<>();
        for (JsonNode m : body.path("data")) {
            String id = m.path("id").asText("");
            if (!id.isEmpty()) {
                list.add(new RemoteModel(id, m.path("display_name").asText(id), null));
            }
        }
        return list;
    }

    private HttpRequest.Builder withAuth(HttpRequest.Builder b, LlmConnection conn) {
        // 官方用 x-api-key；不少中转站只认 Authorization，两个都带上
        return b.header("x-api-key", conn.apiKey())
                .header("Authorization", "Bearer " + conn.apiKey())
                .header("anthropic-version", VERSION);
    }
}
