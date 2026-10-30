package com.zhishiku.common.media;

import com.zhishiku.common.config.AppProperties;
import com.zhishiku.module.llm.client.*;
import com.zhishiku.module.llm.client.adapter.QwenOmniAdapter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class FfmpegAudioSegmentTest {
    @TempDir Path dir;

    /** Opt in with -Dzhishiku.ffmpeg.dir=...; all media and requests stay local. */
    @Test void highBitrateStereoInputBecomesAnUploadableTwoMinuteClipWithATailSegment() throws Exception {
        String binaries=System.getProperty("zhishiku.ffmpeg.dir", "");
        assumeTrue(!binaries.isBlank(), "Set zhishiku.ffmpeg.dir to run real FFmpeg coverage");
        String executable=System.getProperty("os.name").startsWith("Windows") ? "ffmpeg.exe" : "ffmpeg";
        Path source=dir.resolve("stereo.wav"), intermediate=dir.resolve("audio.wav"), part=dir.resolve("part.mp3"), tail=dir.resolve("tail.mp3"), waveTail=dir.resolve("tail.wav");
        Process generator=new ProcessBuilder(Path.of(binaries,executable).toString(), "-v", "error", "-y",
                "-f", "lavfi", "-i", "sine=frequency=440:duration=125", "-ac", "2", "-ar", "48000", source.toString())
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        try {
            assertThat(generator.waitFor(30,TimeUnit.SECONDS)).isTrue();
            assertThat(generator.exitValue()).isZero();
        } finally { if(generator.isAlive())generator.destroyForcibly(); }
        assertThat(Files.size(source)).isGreaterThan(20_000_000);
        AppProperties props=new AppProperties(); props.setFfmpegDir(binaries);
        FfmpegService ffmpeg=new FfmpegService(props);
        ffmpeg.extractAudio(source,intermediate);
        assertThat(Files.size(intermediate)).isBetween(3_900_000L,4_100_000L);
        assertThat(ffmpeg.probe(intermediate).duration()).isCloseTo(125,within(0.05));
        ffmpeg.extractAudioSegment(intermediate,part,2.5,120);
        ffmpeg.extractAudioSegment(intermediate,tail,122.5,2.5);
        assertThat(ffmpeg.probe(part).duration()).isCloseTo(120,within(0.2));
        assertThat(ffmpeg.probe(tail).duration()).isCloseTo(2.5,within(0.2));
        assertThat(Files.size(part)).isBetween(450_000L,512*1024L);
        assertThat(Files.size(tail)).isBetween(1L,20_000L);
        ffmpeg.extractWavSegment(intermediate,waveTail,122.5,2.5);
        assertThat(ffmpeg.probe(waveTail).duration()).isCloseTo(2.5,within(0.05));
        assertThat(Files.size(waveTail)).isBetween(80_000L,81_000L);
        LlmConnection connection=new LlmConnection("qwen_omni","https://provider.invalid/v1","test-key","qwen3.8-omni-flash",8000,0.1);
        LlmRequest request=LlmRequest.of("完整转写").audio(Base64.getEncoder().encodeToString(Files.readAllBytes(part)),"mp3");
        long requestBytes=new QwenOmniAdapter().buildChat(connection,request,ProtocolAdapter.Compat.DEFAULT)
                .bodyPublisher().orElseThrow().contentLength();
        assertThat(requestBytes).isLessThan(1024*1024);
    }
}
