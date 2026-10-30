package com.zhishiku.module.video.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.common.media.MediaStore;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.douyin.client.DouyinHttp;
import com.zhishiku.module.douyin.client.DouyinParser;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.mapper.VideoMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/** 主页拉取、分享链接与播放地址刷新共用的作品入库。仅缓存缩略封面。 */
@Service
@RequiredArgsConstructor
public class VideoIngestService {
    private final VideoMapper videoMapper;
    private final MediaStore mediaStore;
    private final DouyinHttp http;

    public Video save(Long creatorId, JsonNode aweme) {
        String id = aweme.path("aweme_id").asText("");
        BizException.isTrue(id.matches("\\d{10,25}"), "作品不存在或暂时不可访问");
        Video v = new Video();
        v.setAwemeId(id);
        v.setCreatorId(creatorId);
        v.setTitle(aweme.path("desc").asText(""));
        v.setDuration(DouyinParser.durationSeconds(aweme));
        v.setImagePost(DouyinParser.isImagePost(aweme));
        JsonNode stat = aweme.path("statistics");
        v.setDiggCount(stat.path("digg_count").asLong());
        v.setCommentCount(stat.path("comment_count").asLong());
        v.setCollectCount(stat.path("collect_count").asLong());
        v.setShareCount(stat.path("share_count").asLong());
        long ts = aweme.path("create_time").asLong();
        v.setPublishTime(ts == 0 ? null : LocalDateTime.ofInstant(Instant.ofEpochSecond(ts), ZoneId.systemDefault()));
        v.setMediaUrls(JsonUtils.toJson(DouyinParser.mediaUrls(aweme)));
        v.setMusicInfo(JsonUtils.toJson(DouyinParser.musicInfo(aweme)));
        Path cover = mediaStore.videoDir(id).resolve("cover.jpg");
        String url = DouyinParser.coverUrl(aweme);
        v.setCover(Files.exists(cover) || (!url.isBlank() && http.download(List.of(url), cover, 100))
                ? mediaStore.rel(cover) : "");
        videoMapper.upsert(v);
        return videoMapper.selectByAwemeId(id);
    }
}
