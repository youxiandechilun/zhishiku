package com.zhishiku.module.llm.client;

import com.zhishiku.module.llm.client.adapter.ChatCompletionsAdapter;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.net.http.*;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LlmClientRetryTest {
    final HttpClient http = mock(HttpClient.class);
    final List<Long> waits = new ArrayList<>();
    final List<String> logs = new ArrayList<>();
    final LlmClient client = new LlmClient(List.of(new ChatCompletionsAdapter()), http, waits::add);
    final LlmConnection connection = new LlmConnection("chat", "https://model.invalid", "test-key", "test-model", 1024, 0.3);
    final LlmRequest request = LlmRequest.of("system").text("test").onRetry(logs::add);

    @Test void retriesEofAndReturnsSuccessWithVisibleAttemptNumbers() throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new IOException("HTTP/1.1 header parser received no bytes"))
                .thenReturn(response(200, success(), Map.of()));
        assertThat(client.chat(connection, request).text()).isEqualTo("完成");
        assertThat(waits).containsExactly(4000L);
        assertThat(logs).anyMatch(s -> s.contains("第 1/3") && s.contains("4 秒"))
                .anyMatch(s -> s.contains("第 2/3") && s.contains("复用"));
        verify(http, times(2)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test void stopsAfterThreeNetworkFailuresAndKeepsTheOriginalCause() throws Exception {
        IOException eof = new IOException("HTTP/1.1 header parser received no bytes");
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenThrow(eof);
        assertThatThrownBy(() -> client.chat(connection, request)).isInstanceOf(LlmException.class).hasCause(eof);
        assertThat(waits).containsExactly(4000L, 8000L);
        assertThat(logs).anyMatch(s -> s.contains("连续 3 次") && s.contains("上限"));
        verify(http, times(3)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test void rateLimitsHonorRetryAfterAndBoundTheWaitToOneMinute() throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(response(429, "busy", Map.of("Retry-After", List.of("10"))))
                .thenReturn(response(503, "busy", Map.of("Retry-After", List.of("300"))))
                .thenReturn(response(200, success(), Map.of()));
        assertThat(client.chat(connection, request).text()).isEqualTo("完成");
        assertThat(waits).containsExactly(10000L, 60000L);
    }

    @Test void acceptsHttpDatesAndInvalidRetryAfterFallsBackToBackoff() throws Exception {
        String future = ZonedDateTime.now().plusMinutes(5).format(DateTimeFormatter.RFC_1123_DATE_TIME);
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(response(503, "busy", Map.of("Retry-After", List.of(future))))
                .thenReturn(response(408, "busy", Map.of("Retry-After", List.of("invalid"))))
                .thenReturn(response(200, success(), Map.of()));
        client.chat(connection, request);
        assertThat(waits).containsExactly(60000L, 8000L);
    }

    @Test void authorizationErrorsDoNotRetry() throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(response(401, "bad credentials", Map.of()));
        assertThatThrownBy(() -> client.chat(connection, request)).isInstanceOf(LlmException.class)
                .extracting(e -> ((LlmException) e).getStatus()).isEqualTo(401);
        assertThat(waits).isEmpty(); assertThat(logs).isEmpty();
        verify(http).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test void oversizedRequestsReturn413ImmediatelySoTheAudioServiceCanSplitThem() throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(response(413, "Request Entity Too Large", Map.of()));
        assertThatThrownBy(() -> client.chat(connection, request)).isInstanceOf(LlmException.class)
                .extracting(e -> ((LlmException) e).getStatus()).isEqualTo(413);
        assertThat(waits).isEmpty(); assertThat(logs).isEmpty();
        verify(http).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test void cancellationKeepsTheInterruptFlagAndDoesNotRetry() throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenThrow(new InterruptedException());
        try {
            assertThatThrownBy(() -> client.chat(connection, request)).isInstanceOf(LlmException.class)
                    .extracting(e -> ((LlmException) e).getStatus()).isEqualTo(-1);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
            assertThat(waits).isEmpty();
            verify(http).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
        } finally { Thread.interrupted(); }
    }

    @Test void parameterCompatibilitySwitchesDoNotConsumeNetworkRetryBudget() throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(response(400, "use max_completion_tokens instead of max_tokens", Map.of()))
                .thenReturn(response(400, "temperature unsupported", Map.of()))
                .thenThrow(new IOException("connection reset"))
                .thenReturn(response(200, success(), Map.of()));
        assertThat(client.chat(connection, request).text()).isEqualTo("完成");
        assertThat(waits).containsExactly(4000L);
        assertThat(logs.stream().filter(s -> s.contains("参数不兼容"))).hasSize(2);
        verify(http, times(4)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    static HttpResponse<String> response(int status, String body, Map<String, List<String>> headers) {
        return new HttpResponse<>() {
            public int statusCode() { return status; }
            public String body() { return body; }
            public HttpHeaders headers() { return HttpHeaders.of(headers, (k, v) -> true); }
            public HttpRequest request() { return HttpRequest.newBuilder(java.net.URI.create("https://model.invalid")).build(); }
            public Optional<HttpResponse<String>> previousResponse() { return Optional.empty(); }
            public Optional<javax.net.ssl.SSLSession> sslSession() { return Optional.empty(); }
            public java.net.URI uri() { return java.net.URI.create("https://model.invalid"); }
            public HttpClient.Version version() { return HttpClient.Version.HTTP_1_1; }
        };
    }
    static String success() { return "{\"choices\":[{\"message\":{\"content\":\"完成\"},\"finish_reason\":\"stop\"}]}"; }
}
