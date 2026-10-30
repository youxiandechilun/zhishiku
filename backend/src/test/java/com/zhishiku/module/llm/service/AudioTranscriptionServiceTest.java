package com.zhishiku.module.llm.service;

import com.zhishiku.common.media.FfmpegService;
import com.zhishiku.module.llm.client.*;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import com.zhishiku.module.task.executor.TaskContext;
import com.zhishiku.module.task.executor.TaskCanceledException;
import com.zhishiku.module.llm.client.adapter.QwenOmniAdapter;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AudioTranscriptionServiceTest {
    @TempDir Path dir;
    final FfmpegService ffmpeg=mock(FfmpegService.class);
    final LlmClient llm=mock(LlmClient.class);
    final TaskContext ctx=mock(TaskContext.class);
    final AudioTranscriptionService service=new AudioTranscriptionService(llm,ffmpeg);
    final ActiveModelVO model=new ActiveModelVO();
    Path audio;
    @BeforeEach void fixture() throws Exception {
        audio=Files.writeString(dir.resolve("audio.mp3"),"source audio");
        model.setId(2L); model.setProviderName("语音供应商"); model.setProtocol("qwen_omni"); model.setModelId("qwen3.8-omni-flash");
        model.setBaseUrl("https://provider.invalid/v1"); model.setMaxOutputTokens(8000); model.setTemperature(0.1);
        when(ffmpeg.probe(any())).thenReturn(new FfmpegService.MediaInfo(260,true,false));
        doAnswer(call->{Files.writeString(call.getArgument(1,Path.class),"chunk "+call.getArgument(2));return null;})
                .when(ffmpeg).extractAudioSegment(any(),any(),anyDouble(),anyDouble());
        doAnswer(call->{Files.writeString(call.getArgument(1,Path.class),"wav chunk "+call.getArgument(2));return null;})
                .when(ffmpeg).extractWavSegment(any(),any(),anyDouble(),anyDouble());
    }
    LlmResponse speech(String text) { return new LlmResponse("{\"status\":\"ok\",\"transcript\":\""+text+"\",\"sound\":\"\"}",10,20,"stop"); }

    @Test void allSegmentsAreIncludedAndCachedForAnalysisRetries() throws Exception {
        when(llm.chat(any(),any())).thenReturn(speech("第一段"),speech("第二段"),speech("最后一段"));
        var result=service.transcribe(ctx,model,audio);
        assertThat(result.transcript()).contains("第一段","第二段","最后一段","02:00–04:00","04:00–04:20");
        assertThat(result.status()).isEqualTo("recognized");
        assertThat(service.transcribe(ctx,model,audio)).isEqualTo(result);
        verify(llm,times(3)).chat(any(),any());
        try(var files=Files.list(dir)){assertThat(files.map(p->p.getFileName().toString()).toList()).noneMatch(n->n.startsWith("speech-part-"));}
    }

    @Test void successfulSegmentsSurviveALaterSegmentFailureAndResumeWithoutDuplicateCalls() throws Exception {
        when(llm.chat(any(),any())).thenReturn(speech("第一段"))
                .thenThrow(new LlmException(503,"busy")).thenReturn(speech("第二段"),speech("第三段"));
        assertThatThrownBy(()->service.transcribe(ctx,model,audio)).isInstanceOf(LlmException.class);
        assertThat(service.transcribe(ctx,model,audio).transcript()).contains("第一段","第二段","第三段");
        verify(llm,times(4)).chat(any(),any());
    }

    @Test void changedAudioOrModelInvalidateTheTranscriptCache() throws Exception {
        when(ffmpeg.probe(any())).thenReturn(new FfmpegService.MediaInfo(10,true,false));
        when(llm.chat(any(),any())).thenReturn(speech("原话"));
        service.transcribe(ctx,model,audio); model.setModelId("different-model"); service.transcribe(ctx,model,audio);
        Files.writeString(audio,"changed audio"); service.transcribe(ctx,model,audio);
        verify(llm,times(3)).chat(any(),any());
    }

    @Test void denialEmptySpeechAndTruncationCannotBeReportedAsVerifiedSpeech() throws Exception {
        assertThatThrownBy(()->AudioTranscriptionService.parse("我没有收到音频","test")).hasMessageContaining("转写结构");
        assertThatThrownBy(()->AudioTranscriptionService.parse("{\"status\":\"unavailable\"}","test")).hasMessageContaining("未能识别");
        assertThatThrownBy(()->AudioTranscriptionService.parse("{\"status\":\"ok\",\"transcript\":\"\"}","test")).hasMessageContaining("未能识别");
        assertThat(AudioTranscriptionService.parse("{\"status\":\"no_speech\",\"transcript\":\"\",\"sound\":\"钢琴\"}","test").status()).isEqualTo("no_speech");
        when(ffmpeg.probe(any())).thenReturn(new FfmpegService.MediaInfo(10,true,false));
        when(llm.chat(any(),any())).thenReturn(new LlmResponse("一半",10,20,"length"));
        assertThatThrownBy(()->service.transcribe(ctx,model,audio)).hasMessageContaining("截断");
    }

    @Test void a413SplitsOnlyTheRejectedIntervalAndKeepsEveryPartInOrder() throws Exception {
        when(ffmpeg.probe(any())).thenReturn(new FfmpegService.MediaInfo(260,true,false));
        when(llm.chat(any(),any())).thenReturn(speech("前两分钟"))
                .thenThrow(new LlmException(413,"<html>Request Entity Too Large</html>"))
                .thenReturn(speech("中段前半"),speech("中段后半"),speech("最后二十秒"));
        var result=service.transcribe(ctx,model,audio);
        assertThat(result.transcript()).containsSubsequence("00:00–02:00","前两分钟","02:00–03:00","中段前半",
                "03:00–04:00","中段后半","04:00–04:20","最后二十秒");
        assertThat(service.transcribe(ctx,model,audio)).isEqualTo(result);
        verify(llm,times(5)).chat(any(),any());
        verify(ctx).log(contains("HTTP 413"));
        assertNoTemporaryAudio();
    }

    @Test void aSplitPlanAndSuccessfulChildrenResumeAfterAnotherChildFails() throws Exception {
        when(ffmpeg.probe(any())).thenReturn(new FfmpegService.MediaInfo(120,true,false));
        when(llm.chat(any(),any())).thenThrow(new LlmException(413,"too large"))
                .thenReturn(speech("已完成前半段")).thenThrow(new LlmException(503,"busy"))
                .thenReturn(speech("补上后半段"));
        assertThatThrownBy(()->service.transcribe(ctx,model,audio)).isInstanceOf(LlmException.class);
        var result=service.transcribe(ctx,model,audio);
        assertThat(result.transcript()).containsSubsequence("00:00–01:00","已完成前半段","01:00–02:00","补上后半段");
        verify(llm,times(4)).chat(any(),any());
        verify(ffmpeg).extractAudioSegment(eq(audio),any(),eq(0d),eq(120d));
        verify(ffmpeg).extractAudioSegment(eq(audio),any(),eq(0d),eq(60d));
        assertNoTemporaryAudio();
    }

    @Test void oversizedFilesAreSplitBeforeUploadAndSerializedRequestsFitBelowOneMiB() throws Exception {
        when(ffmpeg.probe(any())).thenReturn(new FfmpegService.MediaInfo(120,true,false));
        doAnswer(call->{
            Files.write(call.getArgument(1,Path.class),new byte[(int)(call.getArgument(3,Double.class)*6000)]);
            return null;
        }).when(ffmpeg).extractAudioSegment(any(),any(),anyDouble(),anyDouble());
        AtomicInteger uploaded=new AtomicInteger();
        when(llm.chat(any(),any())).thenAnswer(call->{
            LlmRequest request=call.getArgument(1);
            long size=new QwenOmniAdapter().buildChat(LlmClient.connectionOf(model),request,ProtocolAdapter.Compat.DEFAULT)
                    .bodyPublisher().orElseThrow().contentLength();
            assertThat(size).isLessThan(1024*1024);
            assertThat(Base64.getDecoder().decode(request.getParts().get(1).data())).hasSize(360000);
            return speech("片段"+uploaded.incrementAndGet());
        });
        var result=service.transcribe(ctx,model,audio);
        assertThat(result.transcript()).containsSubsequence("00:00–01:00","片段1","01:00–02:00","片段2");
        assertThat(uploaded).hasValue(2);
        verify(ctx).log(contains("压缩后片段仍超过上传预算"));
        assertNoTemporaryAudio();
    }

    @Test void shortSingleClipsAreAlsoCompressedInsteadOfUploadingTheSourceDirectly() throws Exception {
        when(ffmpeg.probe(any())).thenReturn(new FfmpegService.MediaInfo(10,true,false));
        when(llm.chat(any(),any())).thenAnswer(call->{
            LlmRequest request=call.getArgument(1);
            assertThat(request.getSystem()).isNull();
            assertThat(request.getParts().getFirst().text()).contains("返回 JSON", "完整转写本片段", "no_speech");
            assertThat(new String(Base64.getDecoder().decode(request.getParts().get(1).data()),java.nio.charset.StandardCharsets.UTF_8))
                    .isEqualTo("chunk 0.0");
            return speech("完整短音频");
        });
        assertThat(service.transcribe(ctx,model,audio).transcript()).isEqualTo("完整短音频");
        assertThat(Files.readString(audio)).isEqualTo("source audio");
        assertNoTemporaryAudio();
    }

    @Test void repeated413StopsAtTheMinimumDurationWithAnActionableError() throws Exception {
        when(ffmpeg.probe(any())).thenReturn(new FfmpegService.MediaInfo(120,true,false));
        when(llm.chat(any(),any())).thenThrow(new LlmException(413,"<html>too large</html>"));
        assertThatThrownBy(()->service.transcribe(ctx,model,audio))
                .hasMessageContaining("HTTP 413").hasMessageContaining("最小片段").hasMessageNotContaining("<html>");
        verify(llm,times(5)).chat(any(),any());
        assertNoTemporaryAudio();
    }

    @Test void unrelatedProviderErrorsDoNotCauseSmallerAudioRequests() throws Exception {
        when(ffmpeg.probe(any())).thenReturn(new FfmpegService.MediaInfo(120,true,false));
        when(llm.chat(any(),any())).thenThrow(new LlmException(403,"not entitled"));
        assertThatThrownBy(()->service.transcribe(ctx,model,audio)).isInstanceOf(LlmException.class).hasMessage("not entitled");
        verify(llm).chat(any(),any());
        assertNoTemporaryAudio();
    }

    @Test void anExplicitUnreadableAudioResponseSplitsTheInputWithoutInventingASilentSegment() throws Exception {
        when(ffmpeg.probe(any())).thenReturn(new FfmpegService.MediaInfo(120,true,false));
        when(llm.chat(any(),any())).thenReturn(new LlmResponse("{\"status\":\"unavailable\",\"transcript\":\"\",\"sound\":\"\"}",10,5,"stop"),
                speech("前半段真实口播"),speech("后半段真实口播"));
        var result=service.transcribe(ctx,model,audio);
        assertThat(result.status()).isEqualTo("recognized");
        assertThat(result.transcript()).containsSubsequence("00:00–01:00","前半段真实口播","01:00–02:00","后半段真实口播");
        assertThat(service.transcribe(ctx,model,audio)).isEqualTo(result);
        verify(llm,times(3)).chat(any(),any());
        verify(ctx).log(contains("语音模型未能读取本段音频"));
        assertNoTemporaryAudio();
    }

    @Test void repeatedlyUnreadableAudioStopsInsteadOfBecomingANoSpeechReport() throws Exception {
        when(ffmpeg.probe(any())).thenReturn(new FfmpegService.MediaInfo(120,true,false));
        when(llm.chat(any(),any())).thenReturn(new LlmResponse("{\"status\":\"unavailable\",\"transcript\":\"\"}",10,5,"stop"));
        assertThatThrownBy(()->service.transcribe(ctx,model,audio)).hasMessageContaining("未能读取").hasMessageContaining("最小片段");
        verify(llm,times(7)).chat(any(),any());
        assertNoTemporaryAudio();
    }

    @Test void aShortUnreadableMp3FallsBackToWavAndCachesTheVerifiedWords() throws Exception {
        when(ffmpeg.probe(any())).thenReturn(new FfmpegService.MediaInfo(9,true,false));
        when(llm.chat(any(),any())).thenAnswer(call->{
            LlmRequest request=call.getArgument(1);
            return request.getParts().get(1).mime().equals("mp3")
                    ? new LlmResponse("{\"status\":\"unavailable\",\"transcript\":\"\"}",10,5,"stop") : speech("片尾的真实原话");
        });
        var result=service.transcribe(ctx,model,audio);
        assertThat(result.status()).isEqualTo("recognized");
        assertThat(result.transcript()).isEqualTo("片尾的真实原话");
        assertThat(service.transcribe(ctx,model,audio)).isEqualTo(result);
        verify(llm,times(2)).chat(any(),any());
        verify(ctx).log(contains("改用无损 WAV 重试"));
        assertNoTemporaryAudio();
    }

    @Test void cancellationAfterA413StopsBeforeUploadingChildren() throws Exception {
        when(ffmpeg.probe(any())).thenReturn(new FfmpegService.MediaInfo(120,true,false));
        AtomicBoolean canceled=new AtomicBoolean();
        doAnswer(call->{if(canceled.get())throw new TaskCanceledException();return null;}).when(ctx).checkCanceled();
        when(llm.chat(any(),any())).thenAnswer(call->{canceled.set(true);throw new LlmException(413,"too large");});
        assertThatThrownBy(()->service.transcribe(ctx,model,audio)).isInstanceOf(TaskCanceledException.class);
        verify(llm).chat(any(),any());
        assertNoTemporaryAudio();
    }

    private void assertNoTemporaryAudio() throws Exception {
        try(var files=Files.list(dir)) {
            assertThat(files.map(p->p.getFileName().toString()).toList()).noneMatch(n->n.startsWith("speech-part-"));
        }
    }
}
