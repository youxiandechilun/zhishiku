package com.zhishiku.common.util;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * JSON 工具
 */
public final class JsonUtils {

    public static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private static final Pattern FENCED_JSON = Pattern.compile("```json\\s*([\\s\\S]*?)```");

    private JsonUtils() {
    }

    public static String toJson(Object obj) {
        try {
            return MAPPER.writeValueAsString(obj);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 序列化失败", e);
        }
    }

    public static JsonNode parse(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 解析失败：" + e.getMessage(), e);
        }
    }

    public static <T> T parse(String json, Class<T> type) {
        try {
            return MAPPER.readValue(json, type);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 解析失败：" + e.getMessage(), e);
        }
    }

    public static <T> T parse(String json, TypeReference<T> type) {
        try {
            return MAPPER.readValue(json, type);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 解析失败：" + e.getMessage(), e);
        }
    }

    public static List<String> toStringList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return MAPPER.readValue(json, new TypeReference<>() {
            });
        } catch (Exception e) {
            return List.of();
        }
    }

    public static ObjectNode newObject() {
        return MAPPER.createObjectNode();
    }

    /**
     * 取出模型回复里最后一个 ```json 代码块，没有则返回 null
     */
    public static JsonNode lastFencedJson(String text) {
        if (text == null) {
            return null;
        }
        Matcher m = FENCED_JSON.matcher(text);
        String last = null;
        while (m.find()) {
            last = m.group(1);
        }
        if (last == null) {
            return null;
        }
        try {
            return MAPPER.readTree(last);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 去掉模型回复里最后一个 ```json 代码块，得到正文
     */
    public static String stripLastFencedJson(String text) {
        if (text == null) {
            return "";
        }
        int idx = text.lastIndexOf("```json");
        return idx < 0 ? text.trim() : text.substring(0, idx).trim();
    }
}
