package com.zhishiku.module.llm.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhishiku.common.media.FfmpegService;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.llm.client.*;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import com.zhishiku.module.task.executor.TaskContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** 独立音频到文字步骤；分段完整转写，已成功的片段可在重试时复用。 */
@Service
@RequiredArgsConstructor
public class AudioTranscriptionService {
    private static final int SEGMENT_SECONDS = 120;
    // Base64 adds a third to the file size; leave room for JSON below a 1 MiB gateway limit.
    private static final long MAX_SEGMENT_BYTES = 512 * 1024;
    private static final double MIN_SEGMENT_SECONDS = 5;
    private static final double MAX_WAV_SEGMENT_SECONDS = 15;
    private static final String CACHE_VERSION = "speech-mp3-32k-120s-user-v3";
    private static final String PROMPT = "你是语音转写员，只根据实际听到的音频处理，不要根据标题或常识补写。返回 JSON："
            + "{\"status\":\"ok|no_speech|unavailable\",\"transcript\":\"逐句原话\",\"sound\":\"实际听到的配乐与音效描述\"}。"
            + "完整转写本片段，不要总结、润色或省略。片段内时间从 00:00 开始，只在能确认时标注时间点，不编造时间戳。"
            + "音频无法读取时 status 必须是 unavailable；no_speech 仅用于确实听到音频且没有可辨认语音。";
    private final LlmClient llm;
    private final FfmpegService ffmpeg;

    public record Result(String status, String transcript, String sound, String modelName) { }
    private record Segment(double start, double seconds, Result result) { }

    public Result transcribe(TaskContext ctx, ActiveModelVO model, Path audio) throws IOException {
        double duration = ffmpeg.probe(audio).duration();
        if (!Double.isFinite(duration) || duration <= 0) throw new IllegalStateException("无法确认音轨时长，不能完整转写");
        int count = (int) Math.ceil(duration / SEGMENT_SECONDS);
        Path cacheDir = audio.getParent().resolve("transcripts");
        Files.createDirectories(cacheDir);
        String identity = CACHE_VERSION + "|" + hash(audio) + "|" + model.getId() + "|" + model.getBaseUrl() + "|" + model.getProtocol()
                + "|" + model.getModelId() + "|" + model.getMaxOutputTokens() + "|" + PROMPT;
        String cacheKey = digest(identity.getBytes(StandardCharsets.UTF_8));
        ctx.log("音轨按最多 2 分钟分段转写，共 " + count + " 段；使用 32kbps 压缩，超过大小限制时自动拆分");
        List<Segment> segments = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double start = (double) i * SEGMENT_SECONDS, seconds = Math.min(SEGMENT_SECONDS, duration - start);
            segments.addAll(transcribeSegment(ctx, model, audio, cacheDir.resolve(cacheKey + "-" + i), start, seconds, duration));
        }
        StringBuilder transcript = new StringBuilder(), sound = new StringBuilder();
        for (Segment segment : segments) {
            Result part = segment.result();
            String interval = interval(segment.start(), segment.seconds());
            if (!part.transcript().isBlank()) {
                if (segments.size() > 1) transcript.append("【音轨区间 ").append(interval).append("；段内时间从 00:00 开始】\n");
                transcript.append(part.transcript()).append("\n\n");
            }
            if (!part.sound().isBlank()) sound.append("【").append(interval).append("】").append(part.sound()).append('\n');
        }
        return new Result(transcript.isEmpty() ? "no_speech" : "recognized", transcript.toString().strip(), sound.toString().strip(), model.label());
    }

    private List<Segment> transcribeSegment(TaskContext ctx, ActiveModelVO model, Path audio, Path prefix,
                                            double start, double seconds, double duration) throws IOException {
        ctx.checkCanceled();
        String interval = interval(start, seconds);
        Path cache = suffix(prefix, ".json"), splitPlan = suffix(prefix, ".split");
        Result cached = readCache(cache, model.label());
        if (cached != null) {
            ctx.log("复用语音转写缓存（" + interval + "）");
            return List.of(new Segment(start, seconds, cached));
        }
        if (canSplit(seconds) && Files.isRegularFile(splitPlan)) {
            ctx.log("复用音轨拆分方案（" + interval + "）");
            return splitSegment(ctx, model, audio, prefix, start, seconds, duration);
        }

        ctx.progress(33 + (int) (start * 6 / duration), "语音转写 " + interval + "（" + model.label() + "）");
        String splitReason = "语音模型未能读取本段音频";
        RuntimeException rejection = null;
        String format = "mp3";
        while (true) {
            Path file = Files.createTempFile(audio.getParent(), "speech-part-", "." + format);
            try {
                // Re-encode even a single short segment: cached and imported files may have a higher bitrate.
                if (format.equals("wav")) ffmpeg.extractWavSegment(audio, file, start, seconds);
                else ffmpeg.extractAudioSegment(audio, file, start, seconds);
                long bytes = Files.size(file);
                if (bytes == 0) throw new IllegalStateException("提取的音频片段为空，无法转写：" + interval);
                if (bytes > MAX_SEGMENT_BYTES) {
                    splitReason = "压缩后片段仍超过上传预算";
                } else {
                    ctx.checkCanceled();
                    ctx.log("上传音频 " + interval + "（" + format.toUpperCase(Locale.ROOT) + "，" + (bytes + 1023) / 1024 + " KiB，Base64 约 "
                            + (((bytes + 2) / 3 * 4 + 1023) / 1024) + " KiB）");
                    try {
                        // Some Omni relays return unavailable when these instructions use a custom system message.
                        LlmResponse response = llm.chat(LlmClient.connectionOf(model), LlmRequest.of(null)
                                .text(PROMPT + "请完整识别所附音频。只依据音频，不猜测内容。")
                                .audio(Base64.getEncoder().encodeToString(Files.readAllBytes(file)), format)
                                .maxTokens(Math.min(8000, model.getMaxOutputTokens())).onRetry(ctx::log));
                        ctx.addTokens(response.inputTokens(), response.outputTokens());
                        ctx.checkCanceled();
                        if (response.truncated()) throw new IllegalStateException("语音转写被输出上限截断，请调大语音模型最大输出后重试");
                        Result result = parse(response.text(), model.label());
                        saveCache(ctx, cache, result);
                        return List.of(new Segment(start, seconds, result));
                    } catch (LlmException e) {
                        if (e.getStatus() != 413) throw e;
                        rejection = e;
                        splitReason = "上游返回 HTTP 413（音频请求过大）";
                    } catch (AudioUnavailableException e) {
                        rejection = e;
                        splitReason = "语音模型未能读取本段音频";
                    }
                }
            } finally { Files.deleteIfExists(file); }
            if (format.equals("mp3") && seconds <= MAX_WAV_SEGMENT_SECONDS && rejection instanceof AudioUnavailableException) {
                ctx.checkCanceled();
                ctx.log("语音模型未能读取短 MP3，改用无损 WAV 重试（" + interval + "）");
                format = "wav";
                continue;
            }
            break;
        }

        if (!canSplit(seconds)) {
            throw new IllegalStateException(splitReason + "；" + interval
                    + " 已缩小至最小片段，无法继续拆分。请检查上游语音接口的音频支持与网关限制", rejection);
        }
        ctx.checkCanceled();
        ctx.log(splitReason + "，自动将 " + interval + " 拆成两个更小片段重试");
        // Persist the split before either child runs so retries can resume successful children directly.
        writeCache(ctx, splitPlan, "split");
        return splitSegment(ctx, model, audio, prefix, start, seconds, duration);
    }

    private List<Segment> splitSegment(TaskContext ctx, ActiveModelVO model, Path audio, Path prefix,
                                      double start, double seconds, double duration) throws IOException {
        double half = seconds / 2;
        List<Segment> parts = new ArrayList<>(transcribeSegment(ctx, model, audio, suffix(prefix, "-a"), start, half, duration));
        parts.addAll(transcribeSegment(ctx, model, audio, suffix(prefix, "-b"), start + half, seconds - half, duration));
        return parts;
    }

    private static boolean canSplit(double seconds) { return seconds >= MIN_SEGMENT_SECONDS * 2; }
    private static Path suffix(Path path, String suffix) { return path.resolveSibling(path.getFileName() + suffix); }
    private static String interval(double start, double seconds) { return time(start) + "–" + time(start + seconds); }

    private static class AudioUnavailableException extends IllegalStateException {
        AudioUnavailableException() { super("语音模型未能识别音轨，未取得可用转写；上游返回 unavailable"); }
    }

    static Result parse(String reply, String modelName) {
        JsonNode data = JsonUtils.lastFencedJson(reply);
        if (data == null) {
            try { data = JsonUtils.parse(reply); }
            catch (RuntimeException e) { throw new IllegalStateException("语音模型未返回可核验的转写结构"); }
        }
        String status = data.path("status").asText(), text = data.path("transcript").asText("").strip();
        if ("ok".equals(status) && !text.isBlank()) return new Result("recognized", text, data.path("sound").asText(""), modelName);
        if ("no_speech".equals(status) && text.isBlank()) return new Result("no_speech", "", data.path("sound").asText(""), modelName);
        if ("unavailable".equals(status)) throw new AudioUnavailableException();
        throw new IllegalStateException("语音模型未能识别音轨，未取得可用转写；请检查模型权限与音频能力");
    }

    private static Result readCache(Path file, String modelName) {
        try {
            JsonNode data = JsonUtils.parse(Files.readString(file));
            String status = data.path("status").asText();
            if ((status.equals("recognized") && !data.path("transcript").asText().isBlank())
                    || (status.equals("no_speech") && data.path("transcript").asText().isBlank()))
                return new Result(status, data.path("transcript").asText(""), data.path("sound").asText(""), modelName);
        } catch (IOException | RuntimeException ignored) { }
        return null;
    }

    private static void saveCache(TaskContext ctx, Path file, Result result) {
        writeCache(ctx, file, JsonUtils.toJson(result));
    }

    private static void writeCache(TaskContext ctx, Path file, String content) {
        try {
            Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temporary, content);
            try { Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException e) { ctx.log("语音转写缓存未能写入，当前分析继续"); }
    }

    private static String hash(Path file) throws IOException {
        MessageDigest hash = sha256();
        try (var input = Files.newInputStream(file)) {
            byte[] buffer = new byte[65536]; int read;
            while ((read = input.read(buffer)) != -1) hash.update(buffer, 0, read);
        }
        return HexFormat.of().formatHex(hash.digest());
    }
    private static String digest(byte[] data) { return HexFormat.of().formatHex(sha256().digest(data)); }
    private static MessageDigest sha256() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static String time(double seconds) { long value = Math.round(seconds); return String.format(Locale.ROOT, "%02d:%02d", value / 60, value % 60); }
}
