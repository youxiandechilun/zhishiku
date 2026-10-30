package com.zhishiku.module.video.service;

import com.zhishiku.common.result.PageResult;
import com.zhishiku.module.video.dto.AnalyzeDTO;
import com.zhishiku.module.video.dto.VideoQuery;
import com.zhishiku.module.video.vo.VideoDetailVO;
import com.zhishiku.module.video.vo.VideoVO;

import java.util.List;

public interface VideoService {

    PageResult<VideoVO> page(VideoQuery query);

    VideoDetailVO detail(Long id);

    void delete(List<Long> ids);

    /** 提交分析任务，返回实际排队的视频数 */
    int analyze(AnalyzeDTO dto);
}
