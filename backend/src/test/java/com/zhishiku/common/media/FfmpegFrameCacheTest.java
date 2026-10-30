package com.zhishiku.common.media;

import com.zhishiku.common.config.AppProperties;
import com.zhishiku.common.util.JsonUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import static org.assertj.core.api.Assertions.*;

class FfmpegFrameCacheTest {
    @TempDir Path root;
    final FakeFfmpeg ffmpeg = new FakeFfmpeg();

    @Test void reusesTheSameStandardFramesWithoutAnotherSceneScanOrExtraction() throws Exception {
        Path video = source(), frames = root.resolve("frames");
        var first = ffmpeg.extractKeyFrames(video, frames, 120, 24, 720);
        assertThat(first).hasSize(FfmpegService.planTimes(120, List.of(15.0, 31.0), 24).size());
        assertThat(ffmpeg.extractKeyFrames(video, frames, 120, 24, 720)).isEqualTo(first);
        assertThat(ffmpeg.scans).isEqualTo(1); assertThat(ffmpeg.extractions).isEqualTo(first.size());
    }

    @Test void sourceAndSamplingChangesInvalidateTheCache() throws Exception {
        Path video = source(), frames = root.resolve("frames");
        ffmpeg.extractKeyFrames(video, frames, 120, 24, 720);
        ffmpeg.extractKeyFrames(video, frames, 120, 24, 960);
        ffmpeg.extractKeyFrames(video, frames, 120, 12, 960);
        ffmpeg.extractKeyFrames(video, frames, 130, 12, 960);
        Files.writeString(video, "changed video source");
        ffmpeg.extractKeyFrames(video, frames, 130, 12, 960);
        assertThat(ffmpeg.scans).isEqualTo(5);
    }

    @Test void missingOrTruncatedFramesAndInvalidManifestsAreRebuilt() throws Exception {
        Path video = source(), frames = root.resolve("frames");
        ffmpeg.extractKeyFrames(video, frames, 120, 24, 720);
        Files.delete(frames.resolve("f003.jpg"));
        ffmpeg.extractKeyFrames(video, frames, 120, 24, 720);
        Files.write(frames.resolve("f005.jpg"), new byte[0]);
        ffmpeg.extractKeyFrames(video, frames, 120, 24, 720);
        Files.writeString(frames.resolve("frames-cache.json"), "not-json");
        ffmpeg.extractKeyFrames(video, frames, 120, 24, 720);
        var cache = JsonUtils.parse(Files.readString(frames.resolve("frames-cache.json")));
        ((com.fasterxml.jackson.databind.node.ObjectNode) cache.path("frames").get(0)).put("file", "../outside.jpg");
        Files.writeString(frames.resolve("frames-cache.json"), JsonUtils.toJson(cache));
        ffmpeg.extractKeyFrames(video, frames, 120, 24, 720);
        assertThat(ffmpeg.scans).isEqualTo(5);
    }

    @Test void anInterruptedRebuildDoesNotLeaveAnOldManifest() throws Exception {
        Path video = source(), frames = root.resolve("frames");
        ffmpeg.extractKeyFrames(video, frames, 120, 24, 720);
        ffmpeg.failExtraction = true;
        assertThatThrownBy(() -> ffmpeg.extractKeyFrames(video, frames, 120, 24, 960)).isInstanceOf(IllegalStateException.class);
        assertThat(frames.resolve("frames-cache.json")).doesNotExist();
    }

    Path source() throws IOException { return Files.writeString(root.resolve("video.mp4"), "video source"); }
    static class FakeFfmpeg extends FfmpegService {
        int scans, extractions; boolean failExtraction;
        FakeFfmpeg() { super(new AppProperties()); }
        @Override List<Double> detectScenes(Path video) { scans++; return List.of(15.0, 31.0); }
        @Override void extractFrame(Path video, Path out, double time, int width) {
            if (failExtraction) throw new IllegalStateException("interrupted extraction");
            extractions++;
            try { Files.writeString(out, "frame at " + time + " width " + width); }
            catch (IOException e) { throw new IllegalStateException(e); }
        }
    }
}
