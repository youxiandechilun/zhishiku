package com.zhishiku.module.video.mapper;

import com.zhishiku.module.video.entity.VideoAnalysis;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface VideoAnalysisMapper {

    List<com.zhishiku.module.knowledge.vo.KnowledgeAnalysis> selectVaultReports();

    VideoAnalysis selectByVideoId(Long videoId);

    List<VideoAnalysis> selectByVideoIds(@Param("videoIds") List<Long> videoIds);

    /** 重新分析时覆盖旧报告 */
    int upsert(VideoAnalysis analysis);

    int deleteByVideoIds(@Param("videoIds") List<Long> videoIds);

    int deleteByCreatorIds(@Param("creatorIds") List<Long> creatorIds);
}
