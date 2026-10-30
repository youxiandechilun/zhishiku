package com.zhishiku.module.creator.mapper;

import com.zhishiku.module.creator.dto.CreatorQuery;
import com.zhishiku.module.creator.entity.Creator;
import com.zhishiku.module.creator.vo.CreatorVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface CreatorMapper {

    List<CreatorVO> selectVaultCreators();

    List<CreatorVO> selectPage(CreatorQuery query);

    long count(CreatorQuery query);

    CreatorVO selectVOById(Long id);

    Creator selectById(Long id);

    Creator selectBySecUserId(String secUserId);

    int insert(Creator creator);

    /** 拉取后回写抖音资料 */
    int updateProfile(Creator creator);

    int updateFetchStatus(@Param("id") Long id, @Param("status") String status);

    int updateEdit(@Param("id") Long id, @Param("trackId") Long trackId, @Param("remark") String remark);

    int clearTrack(@Param("trackIds") List<Long> trackIds);
    int resetStaleFetchStatus();

    int deleteByIds(@Param("ids") List<Long> ids);
}
