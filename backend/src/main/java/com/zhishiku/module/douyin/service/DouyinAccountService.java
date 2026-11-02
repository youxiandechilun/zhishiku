package com.zhishiku.module.douyin.service;

import com.zhishiku.common.result.PageResult;
import com.zhishiku.module.douyin.dto.AccountQuery;
import com.zhishiku.module.douyin.dto.LoginInputDTO;
import com.zhishiku.module.douyin.entity.DouyinAccount;
import com.zhishiku.module.douyin.vo.LoginStatusVO;
import com.zhishiku.module.douyin.vo.LoginFrameVO;

import java.util.List;

public interface DouyinAccountService {

    PageResult<DouyinAccount> page(AccountQuery query);

    void setEnabled(List<Long> ids, boolean enabled);

    void delete(List<Long> ids);

    /** 检测登录是否仍然有效，返回最新状态 */
    DouyinAccount check(Long id);

    LoginStatusVO startLogin(String owner);

    LoginStatusVO loginStatus(String owner, String sessionId);

    LoginFrameVO loginFrame(String owner, String sessionId);

    void loginInput(String owner, String sessionId, LoginInputDTO input);

    void cancelLogin(String owner, String sessionId);
}
