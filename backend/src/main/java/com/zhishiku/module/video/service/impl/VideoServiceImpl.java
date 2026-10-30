package com.zhishiku.module.video.service.impl;

import com.zhishiku.common.constant.Status;
import com.zhishiku.common.constant.TaskType;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.common.media.MediaStore;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.common.util.TitleUtils;
import com.zhishiku.module.llm.service.LlmModelService;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.task.service.TaskService;
import com.zhishiku.module.video.dto.AnalyzeDTO;
import com.zhishiku.module.video.dto.VideoQuery;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.mapper.VideoAnalysisMapper;
import com.zhishiku.module.video.mapper.VideoMapper;
import com.zhishiku.module.video.service.VideoService;
import com.zhishiku.module.video.vo.VideoDetailVO;
import com.zhishiku.module.video.vo.VideoVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class VideoServiceImpl implements VideoService {

    private static final List<String> BUSY = List.of(Status.QUEUED, Status.RUNNING);

    private final VideoMapper videoMapper;
    private final VideoAnalysisMapper analysisMapper;
    private final SkillMapper skillMapper;
    private final TaskService taskService;
    private final LlmModelService modelService;
    private final MediaStore mediaStore;
    private final com.zhishiku.module.knowledge.service.KnowledgeVaultService knowledgeVault;

    @Override
    public PageResult<VideoVO> page(VideoQuery query) {
        return PageResult.of(() -> videoMapper.count(query), () -> videoMapper.selectPage(query));
    }

    @Override
    public VideoDetailVO detail(Long id) {
        VideoDetailVO vo = new VideoDetailVO();
        vo.setVideo(BizException.notNull(videoMapper.selectVOById(id), "视频不存在"));
        vo.setAnalysis(analysisMapper.selectByVideoId(id));
        vo.setSkills(skillMapper.selectByVideoId(id));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(List<Long> ids) {
        List<Video> videos = videoMapper.selectByIds(ids);
        analysisMapper.deleteByVideoIds(ids);
        skillMapper.deleteSkillVideosByVideoIds(ids);
        videoMapper.deleteByIds(ids);
        videos.forEach(v -> mediaStore.deleteQuietly(mediaStore.videoDir(v.getAwemeId())));
        knowledgeVault.requestSync();
    }

    @Override
    public int analyze(AnalyzeDTO dto) {
        modelService.requireActive();
        List<Long> ids = switch (dto.getScope()) {
            case "selected" -> {
                BizException.isTrue(dto.getVideoIds() != null && !dto.getVideoIds().isEmpty(), "请先勾选要分析的视频");
                yield dto.getVideoIds();
            }
            case "unanalyzed" -> videoMapper.selectIdsByCreator(
                    BizException.notNull(dto.getCreatorId(), "缺少博主"), List.of(Status.NONE, Status.FAILED));
            default -> videoMapper.selectIdsByCreator(BizException.notNull(dto.getCreatorId(), "缺少博主"), null);
        };
        List<Video> videos = ids.isEmpty() ? List.of() : videoMapper.selectByIds(ids).stream()
                .filter(v -> !BUSY.contains(v.getAnalysisStatus())).toList();
        BizException.isTrue(!videos.isEmpty(), "没有需要分析的视频（可能都已在排队或分析中）");
        videoMapper.updateAnalysisStatus(videos.stream().map(Video::getId).toList(), Status.QUEUED);
        for (Video v : videos) {
            taskService.submit(TaskType.ANALYZE_VIDEO, "分析视频「" + TitleUtils.shortTitle(v.getTitle()) + "」",
                    v.getCreatorId(), v.getId(), null);
        }
        return videos.size();
    }
}
