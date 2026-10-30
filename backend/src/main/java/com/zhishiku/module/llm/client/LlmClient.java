package com.zhishiku.module.llm.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.LongConsumer;
import java.util.stream.Collectors;

/**
 * 统一的大模型调用入口：按供应商协议选择适配器，处理重试与参数兼容
 */
@Slf4j
@Component
public class LlmClient {

    private static final int MAX_ATTEMPTS = 3;

    private final Map<String, ProtocolAdapter> adapters;
    private final Map<String, ProtocolAdapter.Compat> compatCache = new ConcurrentHashMap<>();
    private final HttpClient http;
    private final LongConsumer delay;

    @org.springframework.beans.factory.annotation.Autowired
    public LlmClient(List<ProtocolAdapter> adapters) {
        this(adapters, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20))
                .followRedirects(HttpClient.Redirect.NORMAL).build(), LlmClient::sleep);
    }

    LlmClient(List<ProtocolAdapter> adapters, HttpClient http, LongConsumer delay) {
        this.adapters = adapters.stream().collect(Collectors.toMap(ProtocolAdapter::protocol, Function.identity()));
        this.http = http;
        this.delay = delay;
    }

    public ProtocolAdapter adapter(String protocol) {
        ProtocolAdapter a = adapters.get(protocol);
        if (a == null) {
            throw new LlmException(0, "不支持的接口协议：" + protocol);
        }
        return a;
    }

    public static LlmConnection connectionOf(ActiveModelVO m) {
        return new LlmConnection(m.getProtocol(), m.getBaseUrl(), m.getApiKey(), m.getModelId(),
                m.getMaxOutputTokens(), m.getTemperature());
    }

    public LlmResponse chat(LlmConnection conn, LlmRequest req) {
        ProtocolAdapter adapter = adapter(conn.protocol());
        if (req.hasAudio() && !adapter.supportsAudioInput()) {
            throw new LlmException(0, "当前协议不支持音频输入");
        }
        String cacheKey = conn.base() + "|" + conn.modelId();
        ProtocolAdapter.Compat compat = compatCache.getOrDefault(cacheKey, ProtocolAdapter.Compat.DEFAULT);
        int attempt = 0;
        int compatSwitches = 0;
        while (true) {
            attempt++;
            try {
                JsonNode body = send(adapter.buildChat(conn, req, compat), adapter);
                LlmResponse resp = adapter.parseChat(body);
                if (resp.text() == null || resp.text().isBlank()) {
                    throw new LlmException(0, "模型返回了空内容");
                }
                compatCache.put(cacheKey, compat);
                return resp;
            } catch (LlmException e) {
                // 参数不兼容：切换后重试，不计入重试次数
                ProtocolAdapter.Compat next = adjustCompat(compat, e);
                if (next != null && compatSwitches < 2) {
                    compatSwitches++;
                    attempt--;
                    log.info("模型 {} 参数不兼容，自动调整后重试：{}", conn.modelId(), e.getMessage());
                    req.getRetryLog().accept("模型参数不兼容，自动调整请求参数后重试");
                    compat = next;
                    continue;
                }
                if (!e.retryable() || attempt >= MAX_ATTEMPTS) {
                    if (e.retryable()) req.getRetryLog().accept("模型接口连续 " + attempt + " 次调用失败，已达到自动重试上限；可稍后重试此任务");
                    throw e;
                }
                long wait = Math.max(attempt * 4000L, Math.min(60_000L, e.getRetryAfterMillis()));
                String message = "模型接口暂时失败，第 " + attempt + "/" + MAX_ATTEMPTS + " 次调用未完成；"
                        + (wait / 1000) + " 秒后开始第 " + (attempt + 1) + " 次调用：" + e.getMessage();
                log.warn("{}", message);
                req.getRetryLog().accept(message);
                delay.accept(wait);
                req.getRetryLog().accept("正在进行第 " + (attempt + 1) + "/" + MAX_ATTEMPTS + " 次模型调用，复用本次请求的素材");
            }
        }
    }

    public List<RemoteModel> listModels(LlmConnection conn) {
        ProtocolAdapter adapter = adapter(conn.protocol());
        return adapter.parseListModels(send(adapter.buildListModels(conn), adapter));
    }

    private JsonNode send(HttpRequest request, ProtocolAdapter adapter) {
        HttpResponse<String> resp;
        try {
            resp = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new LlmException(0, "无法连接模型接口：" + e.getMessage(), e, 0);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException(-1, "调用被中断");
        }
        String text = resp.body() == null ? "" : resp.body();
        if (resp.statusCode() >= 400) {
            throw new LlmException(resp.statusCode(), "模型接口返回 " + resp.statusCode() + "：" + errorMessage(text),
                    null, retryAfter(resp.headers().firstValue("Retry-After").orElse("")));
        }
        try {
            return adapter.parseTransport(text);
        } catch (LlmException e) {
            throw e;
        } catch (Exception e) {
            throw new LlmException(0, "模型接口返回的不是 JSON：" + abbreviate(text));
        }
    }

    private static long retryAfter(String value) {
        try { return Math.min(60_000L, Math.max(0L, Math.multiplyExact(Long.parseLong(value.strip()), 1000L))); }
        catch (RuntimeException ignored) {
            try { return Math.min(60_000L, Math.max(0L, Duration.between(ZonedDateTime.now(),
                    ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME)).toMillis())); }
            catch (RuntimeException invalid) { return 0L; }
        }
    }

    private ProtocolAdapter.Compat adjustCompat(ProtocolAdapter.Compat compat, LlmException e) {
        if (e.getStatus() != 400) {
            return null;
        }
        String msg = e.getMessage().toLowerCase();
        if (!compat.useMaxCompletionTokens() && msg.contains("max_tokens") && msg.contains("max_completion_tokens")) {
            return compat.withMaxCompletionTokens();
        }
        if (!compat.omitTemperature() && msg.contains("temperature")) {
            return compat.withoutTemperature();
        }
        return null;
    }

    private static String errorMessage(String body) {
        try {
            JsonNode n = JsonUtils.parse(body);
            JsonNode err = n.path("error");
            if (err.isTextual()) {
                return err.asText();
            }
            if (err.has("message")) {
                return err.path("message").asText();
            }
            if (n.has("message")) {
                return n.path("message").asText();
            }
        } catch (Exception ignored) {
            // 非 JSON 错误体，直接截断返回
        }
        return abbreviate(body);
    }

    private static String abbreviate(String s) {
        return s.length() > 300 ? s.substring(0, 300) + "…" : s;
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException(-1, "调用被中断");
        }
    }
}
