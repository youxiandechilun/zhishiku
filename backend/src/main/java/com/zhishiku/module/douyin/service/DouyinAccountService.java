package com.zhishiku.module.douyin.service;

import com.zhishiku.common.result.PageResult;
import com.zhishiku.module.douyin.dto.AccountQuery;
import com.zhishiku.module.douyin.entity.DouyinAccount;
import com.zhishiku.module.douyin.vo.LoginStatusVO;

import java.util.List;

public interface DouyinAccountService {

    PageResult<DouyinAccount> page(AccountQuery query);

    void setEnabled(List<Long> ids, boolean enabled);

    void delete(List<Long> ids);

    /** 检测登录是否仍然有效，返回最新状态 */
    DouyinAccount check(Long id);

    LoginStatusVO startLogin(boolean showWindow);

    LoginStatusVO loginStatus(String sessionId);

    void cancelLogin(String sessionId);
}
