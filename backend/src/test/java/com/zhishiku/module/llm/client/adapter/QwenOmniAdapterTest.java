package com.zhishiku.module.llm.client.adapter;

import com.zhishiku.module.llm.client.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class QwenOmniAdapterTest {
    final QwenOmniAdapter adapter = new QwenOmniAdapter();
    @Test void audioUsesADataUrlTextOnlyStreamingAndTheCorrectThinkingControl() {
        var connection=new LlmConnection("qwen_omni","https://provider.invalid/v1","test-only","qwen3.8-omni-flash",8000,0.1);
        var body=adapter.chatBody(connection,LlmRequest.of(null).text("转写").audio("YWJj","wav"),ProtocolAdapter.Compat.DEFAULT);
        assertThat(body.path("stream").asBoolean()).isTrue();
        assertThat(body.path("modalities").get(0).asText()).isEqualTo("text");
        assertThat(body.path("reasoning_effort").asText()).isEqualTo("none");
        assertThat(body.path("messages").get(0).path("content").get(1).path("input_audio").path("data").asText()).isEqualTo("data:audio/wav;base64,YWJj");
        assertThat(adapter.buildChat(connection,LlmRequest.of(null).text("test"),ProtocolAdapter.Compat.DEFAULT).uri().toString())
                .isEqualTo("https://provider.invalid/v1/chat/completions");
    }
    @Test void mp3UsesAnExplicitMpegMimeTypeSoTheRelayCanDecodeEverySegment() {
        var connection=new LlmConnection("qwen_omni","https://provider.invalid/v1","test-only","qwen3.8-omni-flash",8000,0.1);
        var body=adapter.chatBody(connection,LlmRequest.of(null).text("转写").audio("YWJj","mp3"),ProtocolAdapter.Compat.DEFAULT);
        var audio=body.path("messages").get(0).path("content").get(1).path("input_audio");
        assertThat(audio.path("data").asText()).isEqualTo("data:audio/mpeg;base64,YWJj");
        assertThat(audio.path("format").asText()).isEqualTo("mp3");
    }
    @Test void streamsKeepOnlyAnswerTextAndTheFinalUsageAndFinishReason() {
        var result=adapter.parseChat(adapter.parseTransport("""
                : keepalive

                data: {"choices":[{"index":0,"delta":{"reasoning_content":"不能当作转写"}}]}

                data: {"choices":[{"index":0,"delta":{"content":"真实"}}]}

                data: {"choices":[{"index":0,"delta":{"content":"口播"},"finish_reason":"stop"}]}

                data: {"choices":[],"usage":{"prompt_tokens":12,"completion_tokens":34}}

                data: [DONE]

                """));
        assertThat(result.text()).isEqualTo("真实口播"); assertThat(result.inputTokens()).isEqualTo(12);
        assertThat(result.outputTokens()).isEqualTo(34); assertThat(result.truncated()).isFalse();
    }
    @Test void partialOrBrokenStreamsAreRetryableAndNeverAcceptedAsCompleteTranscripts() {
        assertThatThrownBy(() -> adapter.parseTransport("data: {\"choices\":[{\"delta\":{\"content\":\"半句话\"}}]}\n\n"))
                .isInstanceOf(LlmException.class).hasMessageContaining("中断");
        assertThatThrownBy(() -> adapter.parseTransport("data: {broken}\n\ndata: [DONE]\n\n"))
                .isInstanceOf(LlmException.class).hasMessageContaining("损坏");
        assertThatThrownBy(() -> adapter.parseTransport("data: {\"error\":{\"message\":\"busy\"}}\n\n"))
                .isInstanceOf(LlmException.class).hasMessageContaining("busy");
    }
    @Test void lengthLimitsRemainVisibleAndAggregatedProxyResponsesAreSupported() {
        assertThat(adapter.parseChat(adapter.parseTransport("data: {\"choices\":[{\"delta\":{\"content\":\"未完\"},\"finish_reason\":\"length\"}]}\n\n")).truncated()).isTrue();
        assertThat(adapter.parseChat(adapter.parseTransport("{\"choices\":[{\"message\":{\"content\":\"完整\"},\"finish_reason\":\"stop\"}]}" )).text()).isEqualTo("完整");
    }
}
