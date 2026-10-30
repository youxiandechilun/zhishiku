package com.zhishiku.module.llm.client.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.llm.client.ProtocolAdapter;

import java.net.URI;
import java.net.http.HttpRequest;
import java.time.Duration;

public abstract class AbstractAdapter implements ProtocolAdapter {

    /** 视频分析可能要几分钟 */
    protected static final Duration CHAT_TIMEOUT = Duration.ofMinutes(10);
    protected static final Duration LIST_TIMEOUT = Duration.ofSeconds(30);

    protected HttpRequest.Builder post(String url, ObjectNode body) {
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(CHAT_TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JsonUtils.toJson(body)));
    }

    protected HttpRequest.Builder get(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(LIST_TIMEOUT).GET();
    }

    protected static int intOf(JsonNode node, String field) {
        return node == null || node.path(field).isMissingNode() ? 0 : node.path(field).asInt(0);
    }

    protected static String dataUrl(String mime, String base64) {
        return "data:" + mime + ";base64," + base64;
    }
}
