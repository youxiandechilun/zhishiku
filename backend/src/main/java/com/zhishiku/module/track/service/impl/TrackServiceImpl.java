package com.zhishiku.module.track.service.impl;

import com.zhishiku.common.exception.BizException;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.track.dto.TrackDTO;
import com.zhishiku.module.track.dto.TrackQuery;
import com.zhishiku.module.track.entity.Track;
import com.zhishiku.module.track.mapper.TrackMapper;
import com.zhishiku.module.track.service.TrackService;
import com.zhishiku.module.track.vo.TrackVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class TrackServiceImpl implements TrackService {

    private final TrackMapper trackMapper;
    private final CreatorMapper creatorMapper;
    private final com.zhishiku.module.skill.mapper.SkillMapper skillMapper;
    private final com.zhishiku.module.knowledge.service.KnowledgeVaultService knowledgeVault;

    @Override
    public PageResult<TrackVO> page(TrackQuery query) {
        return PageResult.of(() -> trackMapper.count(query), () -> trackMapper.selectPage(query));
    }

    @Override
    public List<TrackVO> listAll() {
        return trackMapper.selectAll();
    }

    @Override
    public void add(TrackDTO dto) {
        BizException.isTrue(trackMapper.countByName(dto.getName().trim(), null) == 0, "赛道名称已存在");
        trackMapper.insert(toEntity(dto));
        knowledgeVault.requestSync();
    }

    @Override
    public void update(TrackDTO dto) {
        BizException.isTrue(dto.getId() != null && trackMapper.selectById(dto.getId()) != null, "赛道不存在");
        BizException.isTrue(trackMapper.countByName(dto.getName().trim(), dto.getId()) == 0, "赛道名称已存在");
        trackMapper.update(toEntity(dto));
        knowledgeVault.requestSync();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(List<Long> ids) {
        skillMapper.clearTrack(ids);
        // 赛道删除后，下面的博主变为「未分类」
        creatorMapper.clearTrack(ids);
        trackMapper.deleteByIds(ids);
        knowledgeVault.requestSync();
    }

    private Track toEntity(TrackDTO dto) {
        Track t = new Track();
        t.setId(dto.getId());
        t.setName(dto.getName().trim());
        t.setDescription(Objects.requireNonNullElse(dto.getDescription(), ""));
        t.setColor(Objects.requireNonNullElse(dto.getColor(), "#409EFF"));
        t.setSort(Objects.requireNonNullElse(dto.getSort(), 0));
        return t;
    }
}
