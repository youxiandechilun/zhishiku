package com.zhishiku.module.llm.client.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.llm.client.*;
import org.springframework.stereotype.Component;

/** Qwen Omni 的 OpenAI 兼容接口：音频 data URL、仅文本输出和 SSE 聚合。 */
@Component
public class QwenOmniAdapter extends ChatCompletionsAdapter {
    @Override public String protocol() { return "qwen_omni"; }

    @Override protected ObjectNode chatBody(LlmConnection conn, LlmRequest req, Compat compat) {
        ObjectNode body = super.chatBody(conn, req, compat);
        body.putArray("modalities").add("text");
        body.put("stream", true);
        body.putObject("stream_options").put("include_usage", true);
        if (conn.modelId().startsWith("qwen3.8-")) body.put("reasoning_effort", "none");
        else body.put("enable_thinking", false);
        for (JsonNode message : body.path("messages")) for (JsonNode part : message.path("content")) {
            if ("input_audio".equals(part.path("type").asText())) {
                ObjectNode audio = (ObjectNode) part.path("input_audio");
                String format = audio.path("format").asText();
                String mime = "mp3".equals(format) ? "audio/mpeg" : "audio/" + format;
                audio.put("data", dataUrl(mime, audio.path("data").asText()));
            }
        }
        return body;
    }

    @Override public JsonNode parseTransport(String body) {
        if (body.stripLeading().startsWith("{")) return JsonUtils.parse(body);
        ObjectNode result = JsonUtils.newObject(), message = JsonUtils.newObject();
        StringBuilder text = new StringBuilder(), event = new StringBuilder();
        String[] finish = {null}; boolean[] done = {false};
        for (String line : (body.replace("\r\n", "\n") + "\n\n").split("\n", -1)) {
            if (line.isEmpty()) {
                if (!event.isEmpty()) consume(event.toString(), text, result, finish, done);
                event.setLength(0);
            } else if (line.startsWith("data:")) {
                if (!event.isEmpty()) event.append('\n');
                event.append(line.substring(5).stripLeading());
            }
        }
        if (!done[0] && finish[0] == null) throw new LlmException(0, "语音模型流式响应中断，未收到完成标记");
        message.put("content", text.toString());
        result.putArray("choices").addObject().set("message", message);
        ((ObjectNode) result.path("choices").get(0)).put("finish_reason", finish[0] == null ? "stop" : finish[0]);
        return result;
    }

    private static void consume(String data, StringBuilder text, ObjectNode result, String[] finish, boolean[] done) {
        if (data.equals("[DONE]")) { done[0] = true; return; }
        JsonNode chunk;
        try { chunk = JsonUtils.parse(data); }
        catch (RuntimeException e) { throw new LlmException(0, "语音模型流式响应损坏，无法读取完整转写"); }
        if (chunk.has("error")) throw new LlmException(502, "语音模型流式响应返回错误：" + chunk.path("error").path("message").asText("未知错误"));
        if (chunk.path("usage").isObject()) result.set("usage", chunk.path("usage"));
        for (JsonNode choice : chunk.path("choices")) {
            if (choice.path("index").asInt(0) != 0) continue;
            JsonNode content = choice.path("delta").path("content");
            if (content.isTextual()) text.append(content.asText());
            if (!choice.path("finish_reason").isNull() && choice.has("finish_reason")) finish[0] = choice.path("finish_reason").asText();
        }
    }
}
