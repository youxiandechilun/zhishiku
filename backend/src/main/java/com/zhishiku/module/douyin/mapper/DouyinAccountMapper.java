package com.zhishiku.module.douyin.mapper;

import com.zhishiku.module.douyin.dto.AccountQuery;
import com.zhishiku.module.douyin.entity.DouyinAccount;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface DouyinAccountMapper {

    List<DouyinAccount> selectPage(AccountQuery query);

    long count(AccountQuery query);

    DouyinAccount selectById(Long id);

    DouyinAccount selectByUid(String uid);

    /** 可用账号：已启用且登录有效，最久未使用的排前面（均摊） */
    List<DouyinAccount> selectAvailable();

    int insert(DouyinAccount account);

    int updateLogin(DouyinAccount account);

    int markUsed(Long id);

    int updateStatus(@Param("id") Long id, @Param("status") String status, @Param("lastError") String lastError);

    int updateEnabled(@Param("ids") List<Long> ids, @Param("enabled") Boolean enabled);

    int deleteByIds(@Param("ids") List<Long> ids);
}
