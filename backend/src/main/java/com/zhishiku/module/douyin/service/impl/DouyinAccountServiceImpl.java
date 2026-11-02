package com.zhishiku.module.douyin.service.impl;

import com.zhishiku.common.config.AppProperties;
import com.zhishiku.common.constant.Status;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.module.douyin.client.DouyinLoginManager;
import com.zhishiku.module.douyin.client.DouyinSession;
import com.zhishiku.module.douyin.dto.AccountQuery;
import com.zhishiku.module.douyin.entity.DouyinAccount;
import com.zhishiku.module.douyin.mapper.DouyinAccountMapper;
import com.zhishiku.module.douyin.service.DouyinAccountService;
import com.zhishiku.module.douyin.vo.LoginStatusVO;
import com.zhishiku.module.douyin.vo.LoginFrameVO;
import com.zhishiku.module.douyin.dto.LoginInputDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class DouyinAccountServiceImpl implements DouyinAccountService {

    private final DouyinAccountMapper accountMapper;
    private final DouyinLoginManager loginManager;
    private final AppProperties props;

    @Override
    public PageResult<DouyinAccount> page(AccountQuery query) {
        PageResult<DouyinAccount> page = PageResult.of(() -> accountMapper.count(query),
                () -> accountMapper.selectPage(query));
        page.getRows().forEach(a -> a.setStateFile(null));
        return page;
    }

    @Override
    public void setEnabled(List<Long> ids, boolean enabled) {
        accountMapper.updateEnabled(ids, enabled);
    }

    @Override
    public void delete(List<Long> ids) {
        for (Long id : ids) {
            DouyinAccount a = accountMapper.selectById(id);
            if (a == null) {
                continue;
            }
            try {
                if (!a.getStateFile().isBlank()) {
                    Files.deleteIfExists(props.accountPath().resolve(a.getStateFile()));
                }
                if (!a.getAvatar().isBlank()) {
                    Files.deleteIfExists(props.mediaPath().resolve(a.getAvatar()));
                }
            } catch (IOException e) {
                log.warn("删除账号文件失败：{}", e.getMessage());
            }
        }
        accountMapper.deleteByIds(ids);
    }

    @Override
    public DouyinAccount check(Long id) {
        DouyinAccount a = BizException.notNull(accountMapper.selectById(id), "账号不存在");
        Path state = props.accountPath().resolve(a.getStateFile());
        BizException.isTrue(Files.exists(state), "登录态文件丢失，请重新扫码");
        try (DouyinSession s = DouyinSession.open(props.getDouyin().getBrowserChannel(),
                props.getDouyin().isHeadless(), state)) {
            if (s.isLoggedIn()) {
                s.saveState(state);
                accountMapper.updateStatus(id, Status.VALID, "");
            } else {
                accountMapper.updateStatus(id, Status.INVALID, "登录已失效，请重新扫码");
            }
        }
        DouyinAccount latest = accountMapper.selectById(id);
        latest.setStateFile(null);
        return latest;
    }

    @Override
    public LoginStatusVO startLogin(String owner) {
        return loginManager.start(owner);
    }

    @Override
    public LoginStatusVO loginStatus(String owner, String sessionId) {
        return loginManager.status(owner, sessionId);
    }

    @Override
    public LoginFrameVO loginFrame(String owner, String sessionId) { return loginManager.frame(owner, sessionId); }

    @Override
    public void loginInput(String owner, String sessionId, LoginInputDTO input) { loginManager.input(owner, sessionId, input); }

    @Override
    public void cancelLogin(String owner, String sessionId) {
        loginManager.cancel(owner, sessionId);
    }
}
