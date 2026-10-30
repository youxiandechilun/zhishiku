package com.zhishiku.module.creator.service.impl;

import com.zhishiku.common.constant.Status;
import com.zhishiku.common.constant.TaskType;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.common.media.MediaStore;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.module.creation.mapper.CreationMapper;
import com.zhishiku.module.creator.dto.CreatorAddDTO;
import com.zhishiku.module.creator.dto.CreatorEditDTO;
import com.zhishiku.module.creator.dto.CreatorQuery;
import com.zhishiku.module.creator.entity.Creator;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.creator.service.CreatorService;
import com.zhishiku.module.creator.vo.CreatorVO;
import com.zhishiku.module.douyin.client.DouyinHttp;
import com.zhishiku.module.setting.service.SettingService;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.task.mapper.TaskMapper;
import com.zhishiku.module.task.service.TaskService;
import com.zhishiku.module.track.entity.Track;
import com.zhishiku.module.track.mapper.TrackMapper;
import com.zhishiku.module.video.mapper.VideoAnalysisMapper;
import com.zhishiku.module.video.mapper.VideoMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class CreatorServiceImpl implements CreatorService {

    private final CreatorMapper creatorMapper;
    private final TrackMapper trackMapper;
    private final VideoMapper videoMapper;
    private final VideoAnalysisMapper analysisMapper;
    private final SkillMapper skillMapper;
    private final CreationMapper creationMapper;
    private final TaskMapper taskMapper;
    private final TaskService taskService;
    private final SettingService settingService;
    private final DouyinHttp douyinHttp;
    private final MediaStore mediaStore;
    private final com.zhishiku.module.knowledge.service.KnowledgeVaultService knowledgeVault;

    @Override
    public PageResult<CreatorVO> page(CreatorQuery query) {
        return PageResult.of(() -> creatorMapper.count(query), () -> creatorMapper.selectPage(query));
    }

    @Override
    public CreatorVO detail(Long id) {
        return BizException.notNull(creatorMapper.selectVOById(id), "博主不存在");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long add(CreatorAddDTO dto) {
        BizException.notNull(trackMapper.selectById(dto.getTrackId()), "赛道不存在");
        String secUserId = douyinHttp.resolveSecUserId(dto.getUrl());
        Creator existed = creatorMapper.selectBySecUserId(secUserId);
        if (existed != null) {
            Track t = existed.getTrackId() == null ? null : trackMapper.selectById(existed.getTrackId());
            throw new BizException("该博主已添加过（" + existed.getNickname() + "，赛道："
                    + (t == null ? "未分类" : t.getName()) + "）");
        }
        Creator c = new Creator();
        c.setSecUserId(secUserId);
        c.setHomepageUrl("https://www.douyin.com/user/" + secUserId);
        c.setTrackId(dto.getTrackId());
        c.setNickname("资料获取中…");
        c.setRemark(Objects.requireNonNullElse(dto.getRemark(), ""));
        c.setFetchStatus(Status.PENDING);
        creatorMapper.insert(c);
        submitFetch(c.getId(), "新博主", dto.getFetchCount(), dto.getPopularCount());
        return c.getId();
    }

    @Override
    public void update(CreatorEditDTO dto) {
        BizException.notNull(creatorMapper.selectById(dto.getId()), "博主不存在");
        BizException.notNull(trackMapper.selectById(dto.getTrackId()), "赛道不存在");
        creatorMapper.updateEdit(dto.getId(), dto.getTrackId(), Objects.requireNonNullElse(dto.getRemark(), ""));
        knowledgeVault.requestSync();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(List<Long> ids) {
        List<Creator> creators = ids.stream().map(creatorMapper::selectById).filter(Objects::nonNull).toList();
        List<Long> skillIds = skillMapper.selectIdsByCreatorIds(ids);
        if (!skillIds.isEmpty()) {
            creationMapper.deleteBySkillIds(skillIds);
            skillMapper.deleteSkillVideosBySkillIds(skillIds);
            skillMapper.deleteSourcesBySkillIds(skillIds);
            skillMapper.deleteByIds(skillIds);
        }
        List<String> awemeIds = videoMapper.selectAwemeIdsByCreatorIds(ids);
        List<Long> deletedVideoIds = ids.stream().flatMap(id -> videoMapper.selectIdsByCreator(id, null).stream()).toList();
        if (!deletedVideoIds.isEmpty()) skillMapper.deleteSkillVideosByVideoIds(deletedVideoIds);
        analysisMapper.deleteByCreatorIds(ids);
        videoMapper.deleteByCreatorIds(ids);
        // 运行中的任务会在下一次检查时发现记录已删除并自行停止
        taskMapper.deleteByCreatorIds(ids);
        creatorMapper.deleteByIds(ids);
        creators.forEach(c -> mediaStore.deleteQuietly(mediaStore.creatorDir(c.getId())));
        awemeIds.forEach(a -> mediaStore.deleteQuietly(mediaStore.videoDir(a)));
        knowledgeVault.requestSync();
    }

    @Override
    public void refresh(List<Long> ids, Integer fetchCount, Integer popularCount) {
        for (Long id : ids) {
            Creator c = BizException.notNull(creatorMapper.selectById(id), "博主不存在");
            BizException.isTrue(!Status.FETCHING.equals(c.getFetchStatus()), "「" + c.getNickname() + "」正在拉取中");
            creatorMapper.updateFetchStatus(id, Status.PENDING);
            submitFetch(id, c.getNickname(), fetchCount, popularCount);
        }
    }

    private void submitFetch(Long creatorId, String name, Integer fetchCount, Integer popularCount) {
        int count = fetchCount != null ? fetchCount : settingService.get().getDefaultFetchCount();
        int popular = popularCount != null ? popularCount : settingService.get().getDefaultPopularCount();
        BizException.isTrue(count >= 1 && count <= 1000 && popular >= 0 && popular <= 1000, "拉取数量超出范围");
        taskService.submit(TaskType.FETCH_CREATOR, "拉取博主「" + name + "」最新 " + count + " 条 + 最热 " + popular + " 条",
                creatorId, null, Map.of("count", count, "popularCount", popular));
    }
}
