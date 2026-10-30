package com.zhishiku.module.video.mapper;

import com.zhishiku.module.video.dto.VideoQuery;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.vo.VideoVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface VideoMapper {

    List<VideoVO> selectPage(VideoQuery query);

    long count(VideoQuery query);

    VideoVO selectVOById(Long id);

    Video selectById(Long id);
    Video lockById(Long id);
    Video selectByAwemeId(String awemeId);
    List<Video> selectRecentByCreator(@Param("creatorId") Long creatorId, @Param("count") int count,
                                     @Param("analyzedOnly") boolean analyzedOnly);

    List<Video> selectByIds(@Param("ids") List<Long> ids);

    /** 按状态取博主的视频 ID；statuses 为空则不过滤 */
    List<Long> selectIdsByCreator(@Param("creatorId") Long creatorId, @Param("statuses") List<String> statuses);

    List<String> selectAwemeIdsByCreatorIds(@Param("creatorIds") List<Long> creatorIds);

    /** 拉取时新增或更新（按 aweme_id 去重） */
    int upsert(Video video);

    int updateLocalPath(@Param("id") Long id, @Param("localPath") String localPath, @Param("duration") Double duration);

    int updateMediaUrls(@Param("id") Long id, @Param("mediaUrls") String mediaUrls);

    int updateAnalysisStatus(@Param("ids") List<Long> ids, @Param("status") String status);

    /** 服务重启后，把卡在 queued/running 且没有对应活动任务的视频复位 */
    int resetStaleAnalysisStatus();

    int deleteByIds(@Param("ids") List<Long> ids);

    int deleteByCreatorIds(@Param("creatorIds") List<Long> creatorIds);
}
