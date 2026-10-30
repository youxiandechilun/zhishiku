package com.zhishiku.module.douyin.client;

import com.zhishiku.common.config.AppProperties;
import com.zhishiku.common.constant.Status;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.module.douyin.entity.DouyinAccount;
import com.zhishiku.module.douyin.mapper.DouyinAccountMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 抖音账号池：在启用且有效的账号间轮流使用（最久未用的优先），同一账号同一时间只开一个会话
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DouyinAccountPool {

    private static final long WAIT_TIMEOUT_MS = 10 * 60 * 1000L;

    private final DouyinAccountMapper accountMapper;
    private final AppProperties props;
    private final Map<Long, ReentrantLock> locks = new ConcurrentHashMap<>();

    /**
     * 借一个已登录的账号会话执行 fn；账号失效会自动换下一个
     *
     * @param logger 运行日志输出（可为 null）
     */
    public <T> T execute(Consumer<String> logger, Function<DouyinSession, T> fn) {
        long deadline = System.currentTimeMillis() + WAIT_TIMEOUT_MS;
        while (true) {
            List<DouyinAccount> accounts = accountMapper.selectAvailable();
            if (accounts.isEmpty()) {
                throw new BizException("没有可用的抖音账号，请先到「抖音账号」里扫码登录并启用");
            }
            for (DouyinAccount acc : accounts) {
                ReentrantLock lock = locks.computeIfAbsent(acc.getId(), k -> new ReentrantLock());
                if (!lock.tryLock()) {
                    continue;
                }
                try {
                    return runWith(acc, logger, fn);
                } catch (DouyinException e) {
                    if (!e.isLoginExpired()) {
                        accountMapper.updateStatus(acc.getId(), Status.VALID, e.getMessage());
                        throw e;
                    }
                    accountMapper.updateStatus(acc.getId(), Status.INVALID, "登录已失效，请重新扫码：" + e.getMessage());
                    log(logger, "账号「" + acc.getName() + "」登录已失效，换下一个账号");
                } finally {
                    lock.unlock();
                }
            }
            if (System.currentTimeMillis() > deadline) {
                throw new BizException("等待空闲抖音账号超时");
            }
            sleep();
        }
    }

    private <T> T runWith(DouyinAccount acc, Consumer<String> logger, Function<DouyinSession, T> fn) {
        Path state = props.accountPath().resolve(acc.getStateFile());
        log(logger, "使用抖音账号「" + acc.getName() + "」");
        try (DouyinSession session = DouyinSession.open(props.getDouyin().getBrowserChannel(),
                props.getDouyin().isHeadless(), state)) {
            if (!session.isLoggedIn()) {
                throw new DouyinException("浏览器里已不是登录状态", true);
            }
            if (session.captchaShown()) {
                log(logger, "注意：抖音页面弹出了拼图验证，接口请求可能失败。若持续失败，"
                        + "可把 application.yml 中 app.douyin.headless 改为 false，在弹出的窗口里手动完成拼图");
            }
            accountMapper.markUsed(acc.getId());
            T result = fn.apply(session);
            // 回写刷新后的 cookie，延长登录有效期
            session.saveState(state);
            return result;
        }
    }

    private static void log(Consumer<String> logger, String msg) {
        if (logger != null) {
            logger.accept(msg);
        }
    }

    private static void sleep() {
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException("任务已中断");
        }
    }
}
