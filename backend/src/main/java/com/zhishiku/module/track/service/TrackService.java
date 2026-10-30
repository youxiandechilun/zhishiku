package com.zhishiku.module.track.service;

import com.zhishiku.common.result.PageResult;
import com.zhishiku.module.track.dto.TrackDTO;
import com.zhishiku.module.track.dto.TrackQuery;
import com.zhishiku.module.track.vo.TrackVO;

import java.util.List;

public interface TrackService {

    PageResult<TrackVO> page(TrackQuery query);

    List<TrackVO> listAll();

    void add(TrackDTO dto);

    void update(TrackDTO dto);

    void delete(List<Long> ids);
}
