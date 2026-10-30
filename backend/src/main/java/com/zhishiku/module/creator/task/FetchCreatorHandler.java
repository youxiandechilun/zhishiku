package com.zhishiku.module.creator.task;

import com.fasterxml.jackson.databind.JsonNode;
import com.zhishiku.common.constant.Status;
import com.zhishiku.common.constant.TaskType;
import com.zhishiku.common.media.MediaStore;
import com.zhishiku.module.creator.entity.Creator;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.creator.service.WorkSelection;
import com.zhishiku.module.video.service.VideoIngestService;
import com.zhishiku.module.douyin.client.DouyinAccountPool;
import com.zhishiku.module.douyin.client.DouyinHttp;
import com.zhishiku.module.douyin.client.DouyinParser;
import com.zhishiku.module.douyin.client.DouyinSession;
import com.zhishiku.module.setting.service.SettingService;
import com.zhishiku.module.task.executor.TaskCanceledException;
import com.zhishiku.module.task.executor.TaskContext;
import com.zhishiku.module.task.executor.TaskHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * 扫描公开作品，拉取最新 N 条与点赞最多 M 条的并集（含封面）。
 */
@Component
@RequiredArgsConstructor
public class FetchCreatorHandler implements TaskHandler {

    private final CreatorMapper creatorMapper;
    private final DouyinAccountPool accountPool;
    private final DouyinHttp douyinHttp;
    private final MediaStore mediaStore;
    private final SettingService settingService;
    private final VideoIngestService ingestService;

    @Override
    public String type() {
        return TaskType.FETCH_CREATOR;
    }

    @Override
    public void handle(TaskContext ctx) {
        Creator creator = creatorMapper.selectById(ctx.getTask().getCreatorId());
        if (creator == null) {
            throw new TaskCanceledException();
        }
        int count = ctx.payload().path("count").asInt(30);
        int popularCount = ctx.payload().path("popularCount").asInt(30);
        long interval = settingService.get().getFetchIntervalMs();
        creatorMapper.updateFetchStatus(creator.getId(), Status.FETCHING);
        try {
            int fetched = accountPool.execute(ctx::log, s -> fetch(ctx, s, creator, count, popularCount, interval));
            creatorMapper.updateFetchStatus(creator.getId(), Status.DONE);
            ctx.log("共拉取 " + fetched + " 条作品");
        } catch (RuntimeException e) {
            creatorMapper.updateFetchStatus(creator.getId(), Status.FAILED);
            throw e;
        }
    }

    private int fetch(TaskContext ctx, DouyinSession s, Creator creator, int count, int popularCount, long interval) {
        ctx.progress(5, "获取博主资料");
        JsonNode user = s.userProfile(creator.getSecUserId());
        if (user.isMissingNode() || user.path("nickname").asText().isBlank()) {
            throw new IllegalStateException("没有获取到博主资料，请确认主页链接是否正确");
        }
        updateProfile(creator, user);
        ctx.log("博主：" + creator.getNickname() + "，作品数 " + creator.getAwemeCount());

        WorkSelection selection = new WorkSelection(count, popularCount);
        java.util.Set<String> cursors = new java.util.HashSet<>();
        String cursor = "";
        while (true) {
            ctx.checkCanceled();
            JsonNode page = s.userPosts(creator.getSecUserId(), cursor);
            JsonNode list = page.path("aweme_list");
            if (!list.isArray() || list.isEmpty()) {
                if (page.path("has_more").asInt() == 1) throw new IllegalStateException("作品列表返回不完整，请稍后重试");
                break;
            }
            for (JsonNode aweme : list) {
                selection.accept(aweme);
            }
            ctx.progress(Math.min(65, 10 + 55 * selection.scanned() / Math.max(1, creator.getAwemeCount())),
                    "已扫描 " + selection.scanned() + " 条公开作品，筛选最新与点赞最多的作品");
            if (page.path("has_more").asInt(0) != 1) {
                break;
            }
            cursor = page.path("max_cursor").asText("");
            if (cursor.isBlank() || !cursors.add(cursor)) throw new IllegalStateException("作品分页重复，未能完成排行榜，请稍后重试");
            sleep(interval);
        }
        List<JsonNode> selected = selection.selected();
        ctx.log("已扫描全部可访问作品 " + selection.scanned() + " 条；最新 " + count + " 条 + 点赞最多 "
                + popularCount + " 条，合并去重后 " + selected.size() + " 条");
        int fetched = 0;
        List<Long> savedIds = new java.util.ArrayList<>();
        for (JsonNode aweme : selected) {
            ctx.checkCanceled();
            savedIds.add(ingestService.save(creator.getId(), aweme).getId());
            fetched++;
            ctx.progress(65 + 30 * fetched / selected.size(), "保存作品 " + fetched + "/" + selected.size());
        }
        ctx.setResult(Map.of("videos",fetched,"videoIds",savedIds));
        return fetched;
    }

    private void updateProfile(Creator c, JsonNode user) {
        c.setNickname(user.path("nickname").asText(""));
        String uniqueId = user.path("unique_id").asText("");
        c.setUniqueId(uniqueId.isBlank() ? user.path("short_id").asText("") : uniqueId);
        c.setSignature(user.path("signature").asText(""));
        c.setFollowerCount(user.path("follower_count").asLong(0));
        c.setTotalFavorited(user.path("total_favorited").asLong(0));
        c.setAwemeCount(user.path("aweme_count").asInt(0));
        c.setIpLocation(user.path("ip_location").asText("").replace("IP属地：", ""));
        String avatarUrl = DouyinParser.avatarUrl(user);
        Path avatar = mediaStore.creatorDir(c.getId()).resolve("avatar.jpg");
        if (!avatarUrl.isBlank() && douyinHttp.download(List.of(avatarUrl), avatar, 100)) {
            c.setAvatar(mediaStore.rel(avatar));
        }
        creatorMapper.updateProfile(c);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TaskCanceledException();
        }
    }
}
