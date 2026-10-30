package com.zhishiku.module.video.task;

import com.zhishiku.common.media.*;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.douyin.client.*;
import com.zhishiku.module.llm.client.*;
import com.zhishiku.module.llm.prompt.PromptTemplates;
import com.zhishiku.module.llm.service.LlmModelService;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import com.zhishiku.module.setting.dto.SettingsDTO;
import com.zhishiku.module.setting.service.SettingService;
import com.zhishiku.module.task.entity.Task;
import com.zhishiku.module.task.executor.TaskContext;
import com.zhishiku.module.video.entity.*;
import com.zhishiku.module.video.mapper.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import java.nio.file.*;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AnalyzeVideoHandlerTest {
    @TempDir Path dir;
    final VideoMapper videos = mock(VideoMapper.class);
    final VideoAnalysisMapper reports = mock(VideoAnalysisMapper.class);
    final CreatorMapper creators = mock(CreatorMapper.class);
    final LlmModelService models = mock(LlmModelService.class);
    final SettingService settings = mock(SettingService.class);
    final LlmClient llm = mock(LlmClient.class);
    final PromptTemplates prompts = mock(PromptTemplates.class);
    final FfmpegService ffmpeg = mock(FfmpegService.class);
    final MediaStore media = mock(MediaStore.class);
    final DouyinHttp http = mock(DouyinHttp.class);
    final DouyinAccountPool accounts = mock(DouyinAccountPool.class);
    final TaskContext ctx = mock(TaskContext.class);
    final AnalyzeVideoHandler handler = new AnalyzeVideoHandler(videos,reports,creators,models,settings,llm,prompts,ffmpeg,media,http,accounts,
            new com.zhishiku.module.llm.service.AudioTranscriptionService(llm,ffmpeg));
    void prepare(boolean audioEnabled) throws Exception {
        Task task = new Task(); task.setVideoId(3L); when(ctx.getTask()).thenReturn(task);
        Video video = new Video(); video.setId(3L); video.setCreatorId(1L); video.setAwemeId("7696796091257997414");
        video.setImagePost(false); video.setDuration(6d); when(videos.selectById(3L)).thenReturn(video);
        ActiveModelVO model = new ActiveModelVO(); model.setSupportsAudio(audioEnabled); model.setMaxImages(24);
        model.setProtocol("chat"); model.setModelId("test-model"); model.setMaxOutputTokens(1000); model.setTemperature(0.2);
        when(models.requireActive()).thenReturn(model);
        when(settings.get()).thenReturn(new SettingsDTO());
        ProtocolAdapter adapter = mock(ProtocolAdapter.class); when(adapter.supportsAudioInput()).thenReturn(true);
        when(llm.adapter("chat")).thenReturn(adapter);
        when(media.videoDir(anyString())).thenReturn(dir);
        when(media.rel(any())).thenReturn("videos/test/video.mp4");
        Files.write(dir.resolve("video.mp4"), new byte[]{1});
        Files.write(dir.resolve("frame.jpg"),new byte[]{1,2,3});
        Files.write(dir.resolve("audio.wav"),new byte[]{1,2,3});
        doAnswer(call->{Files.write(call.getArgument(1,Path.class),new byte[]{1,2,3});return null;})
                .when(ffmpeg).extractAudioSegment(any(),any(),anyDouble(),anyDouble());
        when(ffmpeg.probe(any())).thenReturn(new FfmpegService.MediaInfo(6,true,true));
        when(ffmpeg.extractKeyFrames(any(),any(),anyDouble(),anyInt(),anyInt()))
                .thenReturn(List.of(new FfmpegService.Frame(0,dir.resolve("frame.jpg"))));
        when(prompts.render(anyString(),anyMap())).thenReturn("report instruction");
    }
    @Test void anAudioDenialIsRecordedAsUnrecognizedAndNeverBecomesANoSpeechClaim() throws Exception {
        prepare(true);
        when(llm.chat(any(),any())).thenReturn(new LlmResponse("我没有收到音频，无法听到或转录。",10,10,"stop"),
                new LlmResponse("画面报告",20,20,"stop"));
        handler.handle(ctx);
        ArgumentCaptor<VideoAnalysis> report = ArgumentCaptor.forClass(VideoAnalysis.class);
        verify(reports).upsert(report.capture());
        assertThat(report.getValue().getAudioStatus()).isEqualTo("unrecognized");
        assertThat(report.getValue().getTranscript()).isEmpty();
        assertThat(report.getValue().getUsedAudio()).isTrue();
        assertThat(Files.exists(dir.resolve("audio.wav"))).isFalse();
    }
    @Test void anUnavailableModelDoesNotLabelAnExistingAudioTrackAsMissing() throws Exception {
        prepare(false);
        when(llm.chat(any(),any())).thenReturn(new LlmResponse("画面报告",20,20,"stop"));
        handler.handle(ctx);
        ArgumentCaptor<VideoAnalysis> report = ArgumentCaptor.forClass(VideoAnalysis.class);
        verify(reports).upsert(report.capture());
        assertThat(report.getValue().getAudioStatus()).isEqualTo("unavailable");
        assertThat(report.getValue().getUsedAudio()).isFalse();
        verify(ffmpeg,never()).extractAudio(any(),any());
    }
    @Test void verifiedSpeechIsSavedSeparatelyAndPassedAsTextIntoTheVisualReport() throws Exception {
        prepare(true);
        when(llm.chat(any(),any())).thenReturn(new LlmResponse("{\"status\":\"ok\",\"transcript\":\"[00:01] 你好，世界\",\"sound\":\"钢琴配乐\"}",10,10,"stop"),
                new LlmResponse("完整报告",20,20,"stop"));
        handler.handle(ctx);
        ArgumentCaptor<VideoAnalysis> report = ArgumentCaptor.forClass(VideoAnalysis.class);
        verify(reports).upsert(report.capture());
        assertThat(report.getValue().getAudioStatus()).isEqualTo("recognized");
        assertThat(report.getValue().getTranscript()).contains("你好，世界");
        ArgumentCaptor<LlmRequest> requests = ArgumentCaptor.forClass(LlmRequest.class);
        verify(llm,times(2)).chat(any(),requests.capture());
        assertThat(requests.getAllValues().get(0).hasAudio()).isTrue();
        assertThat(requests.getAllValues().get(1).hasAudio()).isFalse();
        assertThat(requests.getAllValues().get(1).getParts()).anyMatch(p -> p.text() != null && p.text().contains("你好，世界"));
    }

    @Test void samplesThePictureTrackWithoutDiscardingTheOverallMediaDuration() throws Exception {
        prepare(false);
        when(ffmpeg.probe(any())).thenReturn(new FfmpegService.MediaInfo(650.528005, true, true, 325.9));
        when(llm.chat(any(),any())).thenReturn(new LlmResponse("画面报告",20,20,"stop"));
        handler.handle(ctx);
        verify(ffmpeg).extractKeyFrames(any(), any(), eq(325.9), eq(24), eq(720));
        verify(videos).updateLocalPath(eq(3L), anyString(), eq(650.528005));
        verify(ctx).log(contains("按实际画面范围抽帧"));
    }

    @Test void independentSpeechFeedsOnlyTextIntoTheExistingAnalysisModel() throws Exception {
        prepare(false);
        ActiveModelVO speech = new ActiveModelVO(); speech.setId(2L); speech.setProtocol("qwen_omni");
        speech.setModelId("qwen3.8-omni-flash"); speech.setProviderName("语音供应商");
        speech.setSupportsAudio(true); speech.setMaxOutputTokens(8000); speech.setTemperature(0.1);
        when(models.getActiveAudio()).thenReturn(speech);
        ProtocolAdapter adapter = mock(ProtocolAdapter.class); when(adapter.supportsAudioInput()).thenReturn(true);
        when(llm.adapter("qwen_omni")).thenReturn(adapter);
        when(llm.chat(any(),any())).thenReturn(new LlmResponse("{\"status\":\"ok\",\"transcript\":\"这是音频里的真实口播\",\"sound\":\"\"}",10,20,"stop"),
                new LlmResponse("综合画面与口播的报告",30,40,"stop"));
        handler.handle(ctx);
        var connections=ArgumentCaptor.forClass(LlmConnection.class); var requests=ArgumentCaptor.forClass(LlmRequest.class);
        verify(llm,times(2)).chat(connections.capture(),requests.capture());
        assertThat(connections.getAllValues()).extracting(LlmConnection::modelId).containsExactly("qwen3.8-omni-flash","test-model");
        assertThat(requests.getAllValues().getFirst().hasAudio()).isTrue();
        assertThat(requests.getAllValues().getLast().hasAudio()).isFalse();
        assertThat(requests.getAllValues().getLast().getParts()).anyMatch(p -> p.text()!=null && p.text().contains("这是音频里的真实口播"));
        var report=ArgumentCaptor.forClass(VideoAnalysis.class); verify(reports).upsert(report.capture());
        assertThat(report.getValue().getAudioStatus()).isEqualTo("recognized");
        assertThat(report.getValue().getAudioModelName()).isEqualTo("语音供应商 / qwen3.8-omni-flash");
        assertThat(report.getValue().getModelName()).contains("test-model");
    }

    @Test void anExplicitSpeechFailureStopsAnalysisRatherThanProducingAVisionOnlyReport() throws Exception {
        prepare(false);
        ActiveModelVO speech = new ActiveModelVO(); speech.setId(2L); speech.setProtocol("chat");
        speech.setModelId("speech"); speech.setSupportsAudio(true); speech.setMaxOutputTokens(8000); speech.setTemperature(0.1);
        when(models.getActiveAudio()).thenReturn(speech);
        when(llm.chat(any(),any())).thenThrow(new LlmException(403,"当前账户无权使用该模型"));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> handler.handle(ctx)).hasMessageContaining("语音转写失败").hasMessageContaining("无权");
        verify(llm).chat(any(),any()); verify(reports,never()).upsert(any());
    }

    @Test void generatedMetadataPreservesLongSummaryTopicTagsAndModelLabel() throws Exception {
        prepare(false);
        ActiveModelVO model = models.requireActive(); model.setProviderName("供应商"); model.setDisplayName("模型".repeat(100));
        String summary = "完整总结📹\n".repeat(1000), topic = "主题".repeat(200);
        var metadata = com.zhishiku.common.util.JsonUtils.newObject().put("summary", summary).put("topic", topic);
        metadata.putArray("tags").add("标签\"\\\n".repeat(200));
        String tags = com.zhishiku.common.util.JsonUtils.toJson(metadata.path("tags"));
        when(llm.chat(any(),any())).thenReturn(new LlmResponse("# 分析报告\n完整正文\n```json\n" +
                com.zhishiku.common.util.JsonUtils.toJson(metadata) + "\n```",20,20,"stop"));
        handler.handle(ctx);
        ArgumentCaptor<VideoAnalysis> report = ArgumentCaptor.forClass(VideoAnalysis.class);
        verify(reports).upsert(report.capture());
        assertThat(report.getValue().getSummary()).isEqualTo(summary);
        assertThat(report.getValue().getTopic()).isEqualTo(topic);
        assertThat(report.getValue().getTags()).isEqualTo(tags);
        assertThat(report.getValue().getModelName()).isEqualTo(model.label());
    }
}
