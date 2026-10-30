package com.zhishiku.module.llm.client.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.llm.client.LlmConnection;
import com.zhishiku.module.llm.client.LlmRequest;
import com.zhishiku.module.llm.client.LlmResponse;
import com.zhishiku.module.llm.client.RemoteModel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.http.HttpRequest;
import java.util.List;

/**
 * OpenAI Responses：POST /responses；模型列表与 Chat 协议相同
 */
@Component
@RequiredArgsConstructor
public class ResponsesAdapter extends AbstractAdapter {

    private final ChatCompletionsAdapter chatAdapter;

    @Override
    public String protocol() {
        return "responses";
    }

    @Override
    public boolean supportsAudioInput() {
        return false;
    }

    @Override
    public HttpRequest buildChat(LlmConnection conn, LlmRequest req, Compat compat) {
        ObjectNode body = JsonUtils.newObject();
        body.put("model", conn.modelId());
        if (req.getSystem() != null && !req.getSystem().isBlank()) {
            body.put("instructions", req.getSystem());
        }
        ArrayNode input = body.putArray("input");
        ObjectNode user = input.addObject().put("role", "user");
        ArrayNode content = user.putArray("content");
        for (LlmRequest.Part p : req.getParts()) {
            switch (p.type()) {
                case LlmRequest.Part.TEXT -> content.addObject().put("type", "input_text").put("text", p.text());
                case LlmRequest.Part.IMAGE -> content.addObject().put("type", "input_image")
                        .put("image_url", dataUrl(p.mime(), p.data()));
                case LlmRequest.Part.AUDIO -> content.addObject().put("type", "input_audio")
                        .putObject("input_audio").put("data", p.data()).put("format", p.mime());
                default -> throw new IllegalArgumentException("未知片段类型 " + p.type());
            }
        }
        body.put("max_output_tokens", req.getMaxTokens() != null ? req.getMaxTokens() : conn.maxOutputTokens());
        if (!compat.omitTemperature()) {
            body.put("temperature", conn.temperature());
        }
        body.put("store", false);
        return post(conn.openAiBase() + "/responses", body)
                .header("Authorization", "Bearer " + conn.apiKey())
                .build();
    }

    @Override
    public LlmResponse parseChat(JsonNode body) {
        String text;
        if (body.hasNonNull("output_text")) {
            text = body.path("output_text").asText("");
        } else {
            StringBuilder sb = new StringBuilder();
            for (JsonNode item : body.path("output")) {
                if (!"message".equals(item.path("type").asText())) {
                    continue;
                }
                for (JsonNode c : item.path("content")) {
                    if ("output_text".equals(c.path("type").asText())) {
                        sb.append(c.path("text").asText(""));
                    }
                }
            }
            text = sb.toString();
        }
        String finish = "incomplete".equals(body.path("status").asText())
                ? body.path("incomplete_details").path("reason").asText("max_output_tokens")
                : "stop";
        JsonNode usage = body.path("usage");
        return new LlmResponse(text, intOf(usage, "input_tokens"), intOf(usage, "output_tokens"), finish);
    }

    @Override
    public HttpRequest buildListModels(LlmConnection conn) {
        return chatAdapter.buildListModels(conn);
    }

    @Override
    public List<RemoteModel> parseListModels(JsonNode body) {
        return chatAdapter.parseListModels(body);
    }
}
