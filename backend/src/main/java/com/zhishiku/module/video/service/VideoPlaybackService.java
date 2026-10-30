package com.zhishiku.module.video.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhishiku.common.constant.Status;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.creator.entity.Creator;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.douyin.client.DouyinAccountPool;
import com.zhishiku.module.douyin.client.DouyinHttp;
import com.zhishiku.module.video.dto.VideoImportDTO;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.mapper.VideoMapper;
import com.zhishiku.module.track.mapper.TrackMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class VideoPlaybackService {
    private final VideoMapper videoMapper;
    private final CreatorMapper creatorMapper;
    private final TrackMapper trackMapper;
    private final VideoIngestService ingest;
    private final DouyinAccountPool accounts;
    private final DouyinHttp http;

    public Long importWork(VideoImportDTO dto) {
        String awemeId = http.resolveAwemeId(dto.getUrl());
        JsonNode work = accounts.execute(null, s -> s.awemeDetail(awemeId));
        BizException.isTrue(awemeId.equals(work.path("aweme_id").asText()), "作品不可访问，请确认分享链接");
        JsonNode author = work.path("author");
        String sec = author.path("sec_uid").asText("");
        BizException.isTrue(!sec.isBlank(), "作品作者资料不可访问");
        com.zhishiku.common.util.TextLimits.identifier(sec, 128, "博主标识");
        Creator creator;
        if (dto.getCreatorId() != null) {
            creator = BizException.notNull(creatorMapper.selectById(dto.getCreatorId()), "博主不存在");
            BizException.isTrue(sec.equals(creator.getSecUserId()), "这条作品属于其他博主，请在「全部视频」中添加");
        } else {
            creator = creatorMapper.selectBySecUserId(sec);
            if (creator == null) {
                if (dto.getTrackId() != null) BizException.notNull(trackMapper.selectById(dto.getTrackId()), "赛道不存在");
                creator = new Creator();
                creator.setSecUserId(sec);
                creator.setHomepageUrl("https://www.douyin.com/user/" + sec);
                creator.setNickname(author.path("nickname").asText("抖音博主"));
                creator.setTrackId(dto.getTrackId());
                creator.setRemark("通过作品分享链接添加");
                creator.setFetchStatus(Status.DONE);
                try { creatorMapper.insert(creator); }
                catch (org.springframework.dao.DuplicateKeyException e) {
                    creator = BizException.notNull(creatorMapper.selectBySecUserId(sec), "添加作者失败，请重试");
                }
            }
        }
        return ingest.save(creator.getId(), work).getId();
    }

    public Map<String, Object> playback(Long id, boolean refresh) {
        Video v = require(id);
        if (refresh || v.getMusicInfo() == null) v = refresh(v);
        JsonNode music = JsonUtils.parse(v.getMusicInfo() == null ? "{}" : v.getMusicInfo());
        return Map.of("imageCount", Boolean.TRUE.equals(v.getImagePost()) ? JsonUtils.toStringList(v.getMediaUrls()).size() : 0,
                "music", music, "shareUrl", "https://www.douyin.com/" + (Boolean.TRUE.equals(v.getImagePost()) ? "note/" : "video/") + v.getAwemeId());
    }

    /** 参数只接受已入库的作品 ID，不接受用户传入的任意远程地址。 */
    public void stream(Long id, String kind, int index, String range, HttpServletResponse response) throws IOException {
        BizException.isTrue(List.of("video", "image", "music").contains(kind), "不支持的媒体类型");
        Video video = require(id);
        HttpResponse<InputStream> upstream = http.openMedia(urls(video, kind, index), range);
        if (upstream == null) upstream = http.openMedia(urls(refresh(video), kind, index), range);
        if (upstream == null) { response.sendError(502, "作品媒体暂时不可用，请在抖音中打开"); return; }
        response.setStatus(upstream.statusCode());
        for (String header : List.of("Content-Type", "Content-Length", "Content-Range", "Accept-Ranges")) {
            upstream.headers().firstValue(header).ifPresent(value -> response.setHeader(header, value));
        }
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        try (InputStream in = upstream.body()) { in.transferTo(response.getOutputStream()); }
    }

    private List<String> urls(Video v, String kind, int index) {
        if (kind.equals("music")) {
            JsonNode music = JsonUtils.parse(v.getMusicInfo() == null ? "{}" : v.getMusicInfo());
            return JsonUtils.toStringList(JsonUtils.toJson(music.path("urls")));
        }
        List<String> urls = JsonUtils.toStringList(v.getMediaUrls());
        if (kind.equals("image")) {
            BizException.isTrue(Boolean.TRUE.equals(v.getImagePost()), "该作品不是图文");
            return index >= 0 && index < urls.size() ? List.of(urls.get(index)) : List.of();
        }
        BizException.isTrue(!Boolean.TRUE.equals(v.getImagePost()), "图文作品请使用图片预览");
        return urls;
    }
    private Video require(Long id) { return BizException.notNull(videoMapper.selectById(id), "作品不存在"); }
    private Video refresh(Video v) {
        JsonNode fresh = accounts.execute(null, s -> s.awemeDetail(v.getAwemeId()));
        BizException.isTrue(v.getAwemeId().equals(fresh.path("aweme_id").asText()), "作品已不可访问，请在抖音中查看");
        return ingest.save(v.getCreatorId(), fresh);
    }
}
