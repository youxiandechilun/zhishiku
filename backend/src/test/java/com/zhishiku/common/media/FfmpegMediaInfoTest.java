package com.zhishiku.common.media;

import com.zhishiku.common.util.JsonUtils;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class FfmpegMediaInfoTest {
    @Test void samplingUsesTheRealVideoTrackWhenAudioOutlastsThePicture() {
        var info = FfmpegService.mediaInfo(JsonUtils.parse("""
                {"format":{"duration":"650.528005"},"streams":[
                  {"codec_type":"audio","duration":"650.528005"},
                  {"codec_type":"video","duration":"325.900000"}]}
                """));
        assertThat(info.duration()).isEqualTo(650.528005);
        assertThat(info.videoDuration()).isEqualTo(325.9);
        assertThat(info.hasAudio()).isTrue(); assertThat(info.hasVideo()).isTrue();
        assertThat(FfmpegService.planTimes(info.videoDuration(), java.util.List.of(), 24))
                .hasSize(24).allMatch(t -> t < info.videoDuration());
    }

    @Test void missingTrackDurationFallsBackToContainerAndAudioOnlyKeepsItsDuration() {
        assertThat(FfmpegService.mediaInfo(JsonUtils.parse("{\"format\":{\"duration\":\"120\"},\"streams\":[{\"codec_type\":\"video\",\"duration\":\"N/A\"}]}"))
                .videoDuration()).isEqualTo(120);
        var audio = FfmpegService.mediaInfo(JsonUtils.parse("{\"format\":{\"duration\":\"20\"},\"streams\":[{\"codec_type\":\"audio\"}]}"));
        assertThat(audio.hasVideo()).isFalse(); assertThat(audio.duration()).isEqualTo(20);
    }
}
