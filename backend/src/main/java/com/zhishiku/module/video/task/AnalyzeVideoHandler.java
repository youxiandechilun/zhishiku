package com.zhishiku.module.video.task;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhishiku.common.constant.Status;
import com.zhishiku.common.constant.TaskType;
import com.zhishiku.common.media.FfmpegService;
import com.zhishiku.common.media.MediaStore;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.creator.vo.CreatorVO;
import com.zhishiku.module.douyin.client.DouyinAccountPool;
import com.zhishiku.module.douyin.client.DouyinHttp;
import com.zhishiku.module.douyin.client.DouyinParser;
import com.zhishiku.module.llm.client.LlmClient;
import com.zhishiku.module.llm.client.LlmRequest;
import com.zhishiku.module.llm.client.LlmResponse;
import com.zhishiku.module.llm.prompt.PromptTemplates;
import com.zhishiku.module.llm.service.LlmModelService;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import com.zhishiku.module.setting.dto.SettingsDTO;
import com.zhishiku.module.setting.service.SettingService;
import com.zhishiku.module.task.executor.TaskCanceledException;
import com.zhishiku.module.task.executor.TaskContext;
import com.zhishiku.module.task.executor.TaskHandler;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.entity.VideoAnalysis;
import com.zhishiku.module.video.mapper.VideoAnalysisMapper;
import com.zhishiku.module.video.mapper.VideoMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 单视频分析：下载 → 抽帧 / 抽音轨 → 视觉模型拆解 → 保存报告
 */
@Component
@RequiredArgsConstructor
public class AnalyzeVideoHandler implements TaskHandler {

    private static final String WITHOUT_AUDIO = "本次没有取得可识别的音频材料，原因见材料中的「音频状态」。"
            + "不能据此推断原素材没有音轨或没有口播。请只整理画面可见字幕，标注字幕画面的时间，"
            + "明确这是画面字幕整理，不是完整口播逐字稿；不要推测配乐、音效、语气或语速。";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final VideoMapper videoMapper;
    private final VideoAnalysisMapper analysisMapper;
    private final CreatorMapper creatorMapper;
    private final LlmModelService modelService;
    private final SettingService settingService;
    private final LlmClient llmClient;
    private final PromptTemplates prompts;
    private final FfmpegService ffmpeg;
    private final MediaStore mediaStore;
    private final DouyinHttp douyinHttp;
    private final DouyinAccountPool accountPool;
    private final com.zhishiku.module.llm.service.AudioTranscriptionService transcriptionService;

    @Override
    public String type() {
        return TaskType.ANALYZE_VIDEO;
    }

    @Override
    public void handle(TaskContext ctx) throws Exception {
        Video video = videoMapper.selectById(ctx.getTask().getVideoId());
        if (video == null) {
            throw new TaskCanceledException();
        }
        List<Long> ids = List.of(video.getId());
        videoMapper.updateAnalysisStatus(ids, Status.RUNNING);
        boolean ok = false;
        try {
            analyze(ctx, video);
            ok = true;
        } finally {
            // 先清掉中断标志，否则后续数据库操作可能失败
            boolean interrupted = Thread.interrupted();
            if (ok) {
                videoMapper.updateAnalysisStatus(ids, Status.DONE);
            } else {
                // 取消时恢复原状态，失败时标记失败
                boolean canceled = interrupted || isCanceled(ctx);
                videoMapper.updateAnalysisStatus(ids, canceled
                        ? (analysisMapper.selectByVideoId(video.getId()) != null ? Status.DONE : Status.NONE)
                        : Status.FAILED);
            }
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void analyze(TaskContext ctx, Video video) throws IOException {
        long preparationStarted = System.nanoTime();
        ActiveModelVO model = modelService.requireActive();
        SettingsDTO settings = settingService.get();
        ActiveModelVO configuredSpeech = modelService.getActiveAudio();
        boolean separateSpeech = configuredSpeech != null;
        ActiveModelVO speechModel = separateSpeech ? configuredSpeech : model;
        boolean speechEnabled = Boolean.TRUE.equals(settings.getSendAudio()) && Boolean.TRUE.equals(speechModel.getSupportsAudio())
                && llmClient.adapter(speechModel.getProtocol()).supportsAudioInput();
        if (separateSpeech && Boolean.TRUE.equals(settings.getSendAudio()) && !speechEnabled)
            throw new IllegalStateException("已选择的语音转写模型未通过音频测试，请在模型管理中重新测试音频");
        CreatorVO creator = creatorMapper.selectVOById(video.getCreatorId());
        Path dir = mediaStore.videoDir(video.getAwemeId());
        int maxFrames = Math.min(settings.getMaxFrames(), model.getMaxImages());

        List<FfmpegService.Frame> frames;
        Path audio = null;
        String audioStatus = Boolean.TRUE.equals(settings.getSendAudio()) ? "unavailable" : "not_requested";
        String transcript = "";
        String soundDescription = "";
        double duration = video.getDuration() == null ? 0 : video.getDuration();
        if (Boolean.TRUE.equals(video.getImagePost())) {
            ctx.progress(10, "下载图文作品图片");
            frames = downloadImages(ctx, video, dir.resolve("images"), maxFrames);
            List<String> musicUrls = JsonUtils.toStringList(JsonUtils.toJson(
                    JsonUtils.parse(video.getMusicInfo() == null ? "{}" : video.getMusicInfo()).path("urls")));
            if (musicUrls.isEmpty() && speechEnabled) {
                JsonNode fresh = accountPool.execute(ctx::log, s -> s.awemeDetail(video.getAwemeId()));
                musicUrls = JsonUtils.toStringList(JsonUtils.toJson(DouyinParser.musicInfo(fresh).path("urls")));
            }
            if (speechEnabled && !musicUrls.isEmpty()) {
                Path source = dir.resolve("music-source.bin");
                if (douyinHttp.download(musicUrls, source, 1000)) {
                    audio = dir.resolve("audio.wav");
                    try { ffmpeg.extractAudio(source, audio); } finally { Files.deleteIfExists(source); }
                }
            }
        } else {
            ctx.progress(5, "下载视频");
            Path file = ensureVideo(ctx, video, dir.resolve("video.mp4"));
            FfmpegService.MediaInfo info = ffmpeg.probe(file);
            if (!info.hasAudio()) audioStatus = "no_audio";
            duration = info.duration();
            if (duration > settings.getMaxVideoSeconds() && !ctx.payload().path("allowLongVideo").asBoolean(false)) {
                throw new IllegalStateException(String.format("视频时长 %.0f 秒，超过「分析参数」里设置的上限 %d 秒",
                        duration, settings.getMaxVideoSeconds()));
            }
            videoMapper.updateLocalPath(video.getId(), mediaStore.rel(file), duration);

            ctx.progress(20, "抽取关键帧");
            Path frameDir = dir.resolve("frames");
            if (info.videoDuration() > 0 && info.videoDuration() + 1 < duration)
                ctx.log(String.format(java.util.Locale.ROOT, "媒体总时长 %.0f 秒，画面轨 %.0f 秒，按实际画面范围抽帧", duration, info.videoDuration()));
            frames = ffmpeg.extractKeyFrames(file, frameDir, info.videoDuration(), maxFrames, settings.getFrameWidth());
            ctx.log("抽取关键帧 " + frames.size() + " 张");

            boolean useAudio = speechEnabled && info.hasAudio();
            if (useAudio) {
                ctx.progress(30, "提取音轨");
                audio = dir.resolve("audio.wav");
                ffmpeg.extractAudio(file, audio);
            } else {
                ctx.log(info.hasAudio() ? "素材含音轨，但当前模型未开启或未通过语音能力测试；本次只分析画面与字幕" : "视频没有音轨");
            }
        }
        if (frames.isEmpty()) {
            throw new IllegalStateException("没有可用于分析的画面");
        }

        boolean sentAudio = audio != null;
        if (audio != null) {
            ctx.progress(33, "单独识别音轨（" + speechModel.label() + "），核对口播材料");
            try {
                var speech = transcriptionService.transcribe(ctx, speechModel, audio);
                transcript = speech.transcript(); audioStatus = speech.status(); soundDescription = speech.sound();
            } catch (RuntimeException e) {
                if (Thread.currentThread().isInterrupted() || e instanceof TaskCanceledException) throw e;
                if (separateSpeech) throw new IllegalStateException("语音转写失败（" + speechModel.label() + "）：" + e.getMessage(), e);
                audioStatus = "unrecognized";
                ctx.log("音频识别未完成：" + e.getClass().getSimpleName() + "；报告会注明未获得口播转写");
            } finally { Files.deleteIfExists(audio); }
            ctx.log("语音识别状态：" + audioStatus + "，转写 " + transcript.length() + " 字");
        }

        ctx.progress(40, "模型分析中（" + model.label() + "），视频越长耗时越久");
        String system = prompts.render(PromptTemplates.ANALYZE,
                Map.of("transcript_instruction", "recognized".equals(audioStatus)
                        ? "以下材料包含独立语音识别步骤得到的转写。忠实整理转写原文，保留可确认时间点，不得用画面字幕替换音频原话。"
                        : "no_speech".equals(audioStatus) ? "音轨已识别，但没有可辨认语音。说明该情况，并依据已提供的音轨描述整理配乐和音效。" : WITHOUT_AUDIO));
        LlmRequest req = LlmRequest.of(system).text(metaText(video, creator, duration, frames.size()));
        req.text("音频状态：" + audioStatus + "。unavailable 表示模型通道不可用，unrecognized 表示识别失败，"
                + "not_requested 表示未开启音频识别，no_audio 表示文件确实没有音轨。只有 recognized / no_speech 可用于声音分析。");
        if (!transcript.isBlank()) req.text("【独立语音转写】\n" + transcript);
        if (transcript.contains("段内时间从 00:00 开始")) req.text("长音轨已分段；每段标题标出原始音轨区间，段内时间从 00:00 开始。引用原视频时间时需加上片段起点，不把不同片段的同名时间混淆。");
        if (!soundDescription.isBlank()) req.text("【音轨声音描述】\n" + soundDescription);
        for (FfmpegService.Frame f : frames) {
            byte[] bytes = Files.readAllBytes(f.path());
            req.text(Boolean.TRUE.equals(video.getImagePost()) ? "[第 " + (frames.indexOf(f) + 1) + " 张图]"
                    : "[画面 " + timeLabel(f.time()) + "]");
            req.image(Base64.getEncoder().encodeToString(bytes), mimeOf(bytes));
        }
        req.text("请按要求输出拆解报告。");

        ctx.log("素材准备完成：" + frames.size() + " 张画面，耗时 "
                + java.util.concurrent.TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - preparationStarted) + " 秒");
        long modelStarted = System.nanoTime();
        LlmResponse resp = llmClient.chat(LlmClient.connectionOf(model), req.onRetry(ctx::log));
        ctx.addTokens(resp.inputTokens(), resp.outputTokens());
        ctx.log("模型返回 " + resp.text().length() + " 字，输入 " + resp.inputTokens() + " / 输出 " + resp.outputTokens() + " token");
        ctx.log("模型接口耗时 " + java.util.concurrent.TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - modelStarted) + " 秒（包含自动重试）");
        if (resp.truncated()) {
            ctx.log("注意：输出达到最大长度被截断，可在模型能力配置里调大「最大输出」");
        }
        ctx.checkCanceled();

        JsonNode meta = JsonUtils.lastFencedJson(resp.text());
        VideoAnalysis a = new VideoAnalysis();
        a.setVideoId(video.getId());
        a.setContent(JsonUtils.stripLastFencedJson(resp.text()));
        a.setSummary(meta == null ? "" : meta.path("summary").asText(""));
        a.setTopic(meta == null ? "" : meta.path("topic").asText(""));
        a.setTags(meta == null || !meta.path("tags").isArray() ? "[]" : JsonUtils.toJson(meta.path("tags")));
        a.setHookScore(meta == null || !meta.path("hook_score").isNumber() ? null : meta.path("hook_score").asDouble());
        a.setUsedAudio(sentAudio);
        a.setAudioStatus(audioStatus);
        a.setTranscript(transcript);
        a.setAudioModelName(sentAudio ? speechModel.label() : "");
        a.setFrameCount(frames.size());
        a.setModelName(model.label());
        a.setInputTokens(resp.inputTokens());
        a.setOutputTokens(resp.outputTokens());
        analysisMapper.upsert(a);
        ctx.setResult(Map.of("topic", a.getTopic(), "frames", frames.size(), "audioStatus", audioStatus));
    }

    /** 确保本地有视频文件；缓存的播放地址过期时用账号刷新一次 */
    private Path ensureVideo(TaskContext ctx, Video video, Path target) {
        if (Files.exists(target)) {
            ctx.log("复用已缓存的视频，无需重新下载");
            return target;
        }
        if (douyinHttp.download(JsonUtils.toStringList(video.getMediaUrls()), target, 50_000)) {
            return target;
        }
        ctx.log("播放地址已过期，重新获取");
        List<String> urls = accountPool.execute(ctx::log,
                s -> DouyinParser.mediaUrls(s.awemeDetail(video.getAwemeId())));
        videoMapper.updateMediaUrls(video.getId(), JsonUtils.toJson(urls));
        if (!douyinHttp.download(urls, target, 50_000)) {
            throw new IllegalStateException("视频下载失败，请稍后重试");
        }
        return target;
    }

    private List<FfmpegService.Frame> downloadImages(TaskContext ctx, Video video, Path dir, int max) {
        List<String> urls = JsonUtils.toStringList(video.getMediaUrls());
        List<FfmpegService.Frame> frames = new ArrayList<>();
        for (int i = 0; i < urls.size() && frames.size() < max; i++) {
            Path p = dir.resolve(String.format("%02d.img", i));
            if (Files.exists(p) || douyinHttp.download(List.of(urls.get(i)), p, 1000)) {
                frames.add(new FfmpegService.Frame(i, p));
            }
        }
        if (frames.isEmpty() && !urls.isEmpty()) {
            ctx.log("图片地址已过期，重新获取");
            List<String> fresh = accountPool.execute(ctx::log,
                    s -> DouyinParser.mediaUrls(s.awemeDetail(video.getAwemeId())));
            videoMapper.updateMediaUrls(video.getId(), JsonUtils.toJson(fresh));
            for (int i = 0; i < fresh.size() && frames.size() < max; i++) {
                Path p = dir.resolve(String.format("%02d.img", i));
                if (douyinHttp.download(List.of(fresh.get(i)), p, 1000)) {
                    frames.add(new FfmpegService.Frame(i, p));
                }
            }
        }
        return frames;
    }

    private String metaText(Video v, CreatorVO c, double duration, int frameCount) {
        StringBuilder sb = new StringBuilder("## 视频信息\n");
        sb.append("- 博主：").append(c == null ? "" : c.getNickname());
        if (c != null && c.getTrackName() != null) {
            sb.append("（赛道：").append(c.getTrackName()).append("）");
        }
        sb.append("\n- 作品类型：").append(Boolean.TRUE.equals(v.getImagePost()) ? "图文" : "视频");
        sb.append("\n- 标题文案：").append(v.getTitle() == null || v.getTitle().isBlank() ? "无" : v.getTitle());
        if (duration > 0) {
            sb.append(String.format(Locale.ROOT, "\n- 时长：%.0f 秒", duration));
        }
        if (v.getPublishTime() != null) {
            sb.append("\n- 发布时间：").append(v.getPublishTime().format(DATE));
        }
        sb.append("\n- 数据：点赞 ").append(v.getDiggCount()).append("，评论 ").append(v.getCommentCount())
                .append("，收藏 ").append(v.getCollectCount()).append("，分享 ").append(v.getShareCount());
        sb.append("\n\n下面是按时间顺序的 ").append(frameCount).append(" 张画面：");
        return sb.toString();
    }

    private boolean isCanceled(TaskContext ctx) {
        try {
            ctx.checkCanceled();
            return false;
        } catch (TaskCanceledException e) {
            return true;
        }
    }

    private static String timeLabel(double t) {
        int s = (int) t;
        return String.format("%02d:%02d.%d", s / 60, s % 60, (int) ((t - s) * 10));
    }

    private static String mimeOf(byte[] b) {
        if (b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[8] == 'W' && b[9] == 'E') {
            return "image/webp";
        }
        if (b.length > 4 && (b[0] & 0xFF) == 0x89 && b[1] == 'P') {
            return "image/png";
        }
        return "image/jpeg";
    }

}
