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
 * OpenAI Chat Completions：POST /chat/completions
 */
@Component
@org.springframework.context.annotation.Primary
public class ChatCompletionsAdapter extends AbstractAdapter {

    @Override
    public String protocol() {
        return "chat";
    }

    @Override
    public HttpRequest buildChat(LlmConnection conn, LlmRequest req, Compat compat) {
        return post(conn.openAiBase() + "/chat/completions", chatBody(conn, req, compat))
                .header("Authorization", "Bearer " + conn.apiKey()).build();
    }

    protected ObjectNode chatBody(LlmConnection conn, LlmRequest req, Compat compat) {
        ObjectNode body = JsonUtils.newObject();
        body.put("model", conn.modelId());
        ArrayNode messages = body.putArray("messages");
        if (req.getSystem() != null && !req.getSystem().isBlank()) {
            messages.addObject().put("role", "system").put("content", req.getSystem());
        }
        ObjectNode user = messages.addObject().put("role", "user");
        ArrayNode content = user.putArray("content");
        for (LlmRequest.Part p : req.getParts()) {
            switch (p.type()) {
                case LlmRequest.Part.TEXT -> content.addObject().put("type", "text").put("text", p.text());
                case LlmRequest.Part.IMAGE -> content.addObject().put("type", "image_url")
                        .putObject("image_url").put("url", dataUrl(p.mime(), p.data()));
                case LlmRequest.Part.AUDIO -> content.addObject().put("type", "input_audio")
                        .putObject("input_audio").put("data", p.data()).put("format", p.mime());
                default -> throw new IllegalArgumentException("未知片段类型 " + p.type());
            }
        }
        int maxTokens = req.getMaxTokens() != null ? req.getMaxTokens() : conn.maxOutputTokens();
        body.put(compat.useMaxCompletionTokens() ? "max_completion_tokens" : "max_tokens", maxTokens);
        if (!compat.omitTemperature()) {
            body.put("temperature", conn.temperature());
        }
        return body;
    }

    @Override
    public LlmResponse parseChat(JsonNode body) {
        JsonNode choice = body.path("choices").path(0);
        JsonNode content = choice.path("message").path("content");
        String text;
        if (content.isArray()) {
            StringBuilder sb = new StringBuilder();
            content.forEach(c -> sb.append(c.path("text").asText("")));
            text = sb.toString();
        } else {
            text = content.asText("");
        }
        JsonNode usage = body.path("usage");
        return new LlmResponse(text, intOf(usage, "prompt_tokens"), intOf(usage, "completion_tokens"),
                choice.path("finish_reason").asText(null));
    }

    @Override
    public HttpRequest buildListModels(LlmConnection conn) {
        return get(conn.openAiBase() + "/models").header("Authorization", "Bearer " + conn.apiKey()).build();
    }

    @Override
    public List<RemoteModel> parseListModels(JsonNode body) {
        List<RemoteModel> list = new ArrayList<>();
        JsonNode data = body.has("data") ? body.path("data") : body;
        for (JsonNode m : data) {
            String id = m.path("id").asText("");
            if (id.isEmpty()) {
                continue;
            }
            Integer ctx = m.has("context_length") ? m.path("context_length").asInt() : null;
            list.add(new RemoteModel(id, m.path("name").asText(id), ctx));
        }
        return list;
    }
}
