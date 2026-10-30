package com.zhishiku.module.llm.client;

import lombok.Getter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 与协议无关的请求：一条 system + 一条由多个片段组成的 user 消息
 */
@Getter
public class LlmRequest {

    private String system;
    private final List<Part> parts = new ArrayList<>();
    private Integer maxTokens;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Consumer<String> retryLog = ignored -> { };

    public static LlmRequest of(String system) {
        LlmRequest r = new LlmRequest();
        r.system = system;
        return r;
    }

    public LlmRequest text(String text) {
        parts.add(new Part(Part.TEXT, text, null, null));
        return this;
    }

    /** base64 图片 */
    public LlmRequest image(String base64, String mime) {
        parts.add(new Part(Part.IMAGE, null, base64, mime));
        return this;
    }

    /** base64 音频，format 如 mp3 / wav */
    public LlmRequest audio(String base64, String format) {
        parts.add(new Part(Part.AUDIO, null, base64, format));
        return this;
    }

    public LlmRequest maxTokens(Integer maxTokens) {
        this.maxTokens = maxTokens;
        return this;
    }

    /** 仅用于本地任务进度，不随模型请求发送。 */
    public LlmRequest onRetry(Consumer<String> listener) {
        retryLog = listener == null ? ignored -> { } : listener;
        return this;
    }

    public boolean hasAudio() {
        return parts.stream().anyMatch(p -> Part.AUDIO.equals(p.type()));
    }

    /**
     * @param type  text / image / audio
     * @param data  图片或音频的 base64
     * @param mime  图片的 mime，或音频的格式
     */
    public record Part(String type, String text, String data, String mime) {
        public static final String TEXT = "text";
        public static final String IMAGE = "image";
        public static final String AUDIO = "audio";
    }
}
