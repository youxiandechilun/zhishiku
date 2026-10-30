package com.zhishiku.module.track.mapper;

import com.zhishiku.module.track.dto.TrackQuery;
import com.zhishiku.module.track.entity.Track;
import com.zhishiku.module.track.vo.TrackVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface TrackMapper {

    List<TrackVO> selectPage(TrackQuery query);

    long count(TrackQuery query);

    List<TrackVO> selectAll();

    Track selectById(Long id);

    int countByName(@Param("name") String name, @Param("excludeId") Long excludeId);

    int insert(Track track);

    int update(Track track);

    int deleteByIds(@Param("ids") List<Long> ids);
}
