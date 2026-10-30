package com.zhishiku.common.media;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhishiku.common.config.AppProperties;
import com.zhishiku.common.util.JsonUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;

/**
 * ffmpeg 封装：探测、抽音轨、抽关键帧
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FfmpegService {

    private static final Pattern PTS_TIME = Pattern.compile("pts_time:([0-9.]+)");
    /** 开头 3 秒是钩子，抽得更密 */
    private static final double[] HOOK_TIMES = {0.2, 1.0, 1.8, 2.6};
    private static final double SCENE_THRESHOLD = 0.3;
    private static final double MIN_GAP = 1.0;

    private final AppProperties props;

    public record MediaInfo(double duration, boolean hasAudio, boolean hasVideo, double videoDuration) {
        public MediaInfo(double duration, boolean hasAudio, boolean hasVideo) {
            this(duration, hasAudio, hasVideo, duration);
        }
    }

    public record Frame(double time, Path path) {
    }

    public MediaInfo probe(Path file) {
        String out = run(List.of(bin("ffprobe"), "-v", "error", "-show_entries", "format=duration:stream=codec_type,duration",
                "-of", "json", file.toString()), 60, false);
        return mediaInfo(JsonUtils.parse(out));
    }

    static MediaInfo mediaInfo(JsonNode n) {
        boolean audio = false;
        boolean video = false;
        double videoDuration = 0;
        for (JsonNode s : n.path("streams")) {
            String t = s.path("codec_type").asText();
            audio |= "audio".equals(t);
            video |= "video".equals(t);
            if ("video".equals(t)) {
                double streamDuration = s.path("duration").asDouble(0);
                if (Double.isFinite(streamDuration) && streamDuration > 0) videoDuration = Math.max(videoDuration, streamDuration);
            }
        }
        double duration = n.path("format").path("duration").asDouble(videoDuration);
        return new MediaInfo(duration, audio, video, videoDuration > 0 ? videoDuration : duration);
    }

    /** 本地中间音轨保留为单声道 16kHz PCM WAV，上传片段只做一次有损压缩。 */
    public void extractAudio(Path video, Path out) {
        run(List.of(bin("ffmpeg"), "-y", "-i", video.toString(), "-vn", "-ac", "1", "-ar", "16000", "-c:a", "pcm_s16le",
                out.toString()), 300, true);
    }

    /** 转写片段统一为 16kHz 单声道、32kbps MP3，旧音轨和高码率来源也按同一上传预算处理。 */
    public void extractAudioSegment(Path audio, Path out, double start, double seconds) {
        run(List.of(bin("ffmpeg"), "-y", "-ss", fmt(start), "-i", audio.toString(), "-t", fmt(seconds),
                "-map", "0:a:0", "-map_metadata", "-1", "-vn", "-ac", "1", "-ar", "16000",
                "-c:a", "libmp3lame", "-b:a", "32k", out.toString()), 120, true);
    }

    /** 短片段的无损兼容上传，供上游无法读取 MP3 时回退使用。 */
    public void extractWavSegment(Path audio, Path out, double start, double seconds) {
        run(List.of(bin("ffmpeg"), "-y", "-ss", fmt(start), "-i", audio.toString(), "-t", fmt(seconds),
                "-map", "0:a:0", "-map_metadata", "-1", "-vn", "-ac", "1", "-ar", "16000",
                "-c:a", "pcm_s16le", out.toString()), 120, true);
    }

    /**
     * 按「开头 3 秒加密 + 镜头切换点 + 均匀补齐」规划并抽取关键帧
     */
    public List<Frame> extractKeyFrames(Path video, Path outDir, double duration, int maxFrames, int width)
            throws IOException {
        Files.createDirectories(outDir);
        String cacheKey = frameCacheKey(video, duration, maxFrames, width);
        List<Frame> cached = cachedFrames(outDir, cacheKey, maxFrames, duration);
        if (!cached.isEmpty()) {
            log.info("复用 {} 张关键帧：{}", cached.size(), video.getFileName());
            return cached;
        }
        // A failed rebuild must never leave a manifest pointing at partly replaced frames.
        Files.deleteIfExists(outDir.resolve("frames-cache.json"));
        List<Double> scenes = duration > 4 ? detectScenes(video) : List.of();
        List<Double> times = planTimes(duration, scenes, maxFrames);
        List<Frame> frames = new ArrayList<>();
        for (int i = 0; i < times.size(); i++) {
            double t = times.get(i);
            Path out = outDir.resolve(String.format("f%03d.jpg", i));
            extractFrame(video, out, t, width);
            if (Files.exists(out) && Files.size(out) > 0) {
                frames.add(new Frame(t, out));
            }
        }
        if (frames.size() == times.size()) saveFrameCache(outDir, cacheKey, frames);
        return frames;
    }

    void extractFrame(Path video, Path out, double time, int width) {
        run(List.of(bin("ffmpeg"), "-y", "-ss", fmt(time), "-i", video.toString(), "-frames:v", "1",
                "-vf", "scale=" + width + ":-2", "-q:v", "4", out.toString()), 60, true);
    }

    private static String frameCacheKey(Path video, double duration, int maxFrames, int width) throws IOException {
        try {
            String identity = JsonUtils.toJson(List.of("hook-scene-v1", video.toAbsolutePath().normalize().toString(),
                    Files.size(video), Files.getLastModifiedTime(video).toMillis(), duration, maxFrames, width));
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    private static List<Frame> cachedFrames(Path dir, String key, int maxFrames, double duration) {
        try {
            Path manifest = dir.resolve("frames-cache.json");
            if (!Files.isRegularFile(manifest)) return List.of();
            JsonNode cache = JsonUtils.parse(Files.readString(manifest));
            if (!key.equals(cache.path("key").asText()) || !cache.path("frames").isArray()
                    || cache.path("frames").isEmpty() || cache.path("frames").size() > maxFrames) return List.of();
            List<Frame> frames = new ArrayList<>();
            double previous = -1;
            for (JsonNode entry : cache.path("frames")) {
                String name = entry.path("file").asText();
                double time = entry.path("time").asDouble(-1);
                if (!name.matches("f\\d{3}\\.jpg") || !Double.isFinite(time) || time < 0 || time < previous || time > Math.max(duration, 0.1)) return List.of();
                Path file = dir.resolve(name);
                if (!Files.isRegularFile(file) || Files.size(file) <= 0 || Files.size(file) != entry.path("bytes").asLong()) return List.of();
                frames.add(new Frame(time, file)); previous = time;
            }
            return frames;
        } catch (IOException | RuntimeException ignored) { return List.of(); }
    }

    private static void saveFrameCache(Path dir, String key, List<Frame> frames) {
        if (frames.isEmpty()) return;
        try {
            var cache = JsonUtils.newObject().put("key", key);
            var rows = cache.putArray("frames");
            for (Frame frame : frames) rows.addObject().put("file", frame.path().getFileName().toString())
                    .put("time", frame.time()).put("bytes", Files.size(frame.path()));
            Path temporary = dir.resolve("frames-cache.json.tmp"), target = dir.resolve("frames-cache.json");
            Files.writeString(temporary, JsonUtils.toJson(cache));
            try { Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ignored) { Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException e) { log.debug("关键帧缓存写入失败：{}", e.getMessage()); }
    }

    /** 生成一段 2 秒测试音，用于检测模型是否接受音频 */
    public void makeTestTone(Path out) {
        run(List.of(bin("ffmpeg"), "-y", "-f", "lavfi", "-i", "sine=frequency=440:duration=2", "-ac", "1",
                "-ar", "16000", out.toString()), 30, true);
    }

    List<Double> detectScenes(Path video) {
        String out = run(List.of(bin("ffmpeg"), "-hide_banner", "-i", video.toString(), "-an",
                "-filter:v", "select='gt(scene," + SCENE_THRESHOLD + ")',showinfo", "-f", "null", "-"), 600, false);
        List<Double> list = new ArrayList<>();
        Matcher m = PTS_TIME.matcher(out);
        while (m.find()) {
            list.add(Double.parseDouble(m.group(1)));
        }
        return list;
    }

    static List<Double> planTimes(double duration, List<Double> scenes, int maxFrames) {
        double end = Math.max(0.1, duration - 0.2);
        TreeSet<Double> chosen = new TreeSet<>();
        for (double t : HOOK_TIMES) {
            if (t < end) {
                chosen.add(t);
            }
        }
        if (chosen.isEmpty()) {
            chosen.add(0.0);
        }
        int budget = maxFrames - chosen.size();
        // 镜头切换点：太多时等距挑选
        List<Double> candidates = scenes.stream().filter(t -> t > 3 && t < end).toList();
        if (budget > 0 && !candidates.isEmpty()) {
            int take = Math.min(budget, candidates.size());
            double step = (double) candidates.size() / take;
            for (int i = 0; i < take; i++) {
                addWithGap(chosen, candidates.get((int) (i * step)));
            }
        }
        // 均匀补齐，保证没有镜头切换的口播视频也能覆盖全程
        int remain = maxFrames - chosen.size();
        if (remain > 0 && end > 3) {
            double step = (end - 3) / (remain + 1);
            for (int i = 1; i <= remain; i++) {
                addWithGap(chosen, 3 + step * i);
            }
        }
        return new ArrayList<>(chosen).subList(0, Math.min(maxFrames, chosen.size()));
    }

    private static void addWithGap(TreeSet<Double> set, double t) {
        Double lower = set.floor(t);
        Double higher = set.ceiling(t);
        if ((lower == null || t - lower >= MIN_GAP) && (higher == null || higher - t >= MIN_GAP)) {
            set.add(t);
        }
    }

    private String bin(String name) {
        String dir = props.getFfmpegDir();
        return dir == null || dir.isBlank() ? name : Path.of(dir, name).toString();
    }

    private static String fmt(double t) {
        return String.format(Locale.ROOT, "%.2f", t);
    }

    private String run(List<String> cmd, int timeoutSeconds, boolean failOnError) {
        Process p = null;
        try {
            p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            Process proc = p;
            // 单独线程读输出，避免缓冲区写满导致进程阻塞
            StringBuilder sb = new StringBuilder();
            Thread reader = Thread.ofVirtual().start(() -> {
                try {
                    sb.append(new String(proc.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
                } catch (IOException ignored) {
                    // 进程被终止时读取会中断
                }
            });
            if (!p.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                throw new IllegalStateException("ffmpeg 执行超时");
            }
            reader.join(5000);
            String out = sb.toString();
            if (failOnError && p.exitValue() != 0) {
                throw new IllegalStateException("ffmpeg 执行失败：" + tail(out));
            }
            return out;
        } catch (IOException e) {
            throw new IllegalStateException("无法运行 ffmpeg，请确认已安装并加入 PATH：" + e.getMessage(), e);
        } catch (InterruptedException e) {
            if (p != null) {
                p.destroyForcibly();
            }
            Thread.currentThread().interrupt();
            throw new IllegalStateException("ffmpeg 被中断");
        }
    }

    private static String tail(String s) {
        return s.length() > 400 ? s.substring(s.length() - 400) : s;
    }
}
