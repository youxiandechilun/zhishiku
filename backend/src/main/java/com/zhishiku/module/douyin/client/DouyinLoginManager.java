package com.zhishiku.module.douyin.client;

// 扫码登录流程参考 MediaCrawler media_platform/douyin/login.py
// Copyright (c) 2025 relakkes@gmail.com — NON-COMMERCIAL LEARNING LICENSE 1.1
// 说明：验证操作由用户通过网页画面手动完成，不包含验证码识别或自动求解。

import com.fasterxml.jackson.databind.JsonNode;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.zhishiku.common.config.AppProperties;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.module.douyin.entity.DouyinAccount;
import com.zhishiku.module.douyin.dto.LoginInputDTO;
import com.zhishiku.module.douyin.mapper.DouyinAccountMapper;
import com.zhishiku.module.douyin.vo.LoginFrameVO;
import com.zhishiku.module.douyin.vo.LoginStatusVO;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 抖音扫码登录：后台打开浏览器取二维码，前端轮询状态
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DouyinLoginManager {

    private static final long KEEP_FINISHED_MS = 10 * 60_000;
    private static final String QR_SELECTOR = "#animate_qrcode_container img";
    private static final String PANEL_SELECTOR = "#login-panel-new";

    private final AppProperties props;
    private final DouyinAccountMapper accountMapper;
    private final DouyinHttp douyinHttp;
    private final DouyinLoginBrowserFactory browserFactory;
    private final Map<String, LoginJob> jobs = new ConcurrentHashMap<>();
    private int runningJobs;

    public synchronized LoginStatusVO start(String owner) {
        for (LoginJob active : jobs.values()) {
            if (active.owner.equals(owner) && !active.finished() && !active.canceled) return active.toVO();
            BizException.isTrue(!active.owner.equals(owner) || !active.canceled || active.ended,
                    "上一登录会话正在关闭，请稍后重试");
        }
        BizException.isTrue(runningJobs < Math.max(1, Math.min(20, props.getDouyin().getMaxLoginSessions())),
                "同时进行的扫码登录太多，请稍后再试");
        LoginJob job = new LoginJob(UUID.randomUUID().toString().replace("-", ""), owner);
        jobs.put(job.id, job);
        runningJobs++;
        Thread t = new Thread(job::run, "douyin-login-" + job.id.substring(0, 6));
        t.setDaemon(true);
        t.start();
        return job.toVO();
    }

    private LoginJob owned(String owner, String id) {
        LoginJob job = jobs.get(id);
        BizException.isTrue(job != null && job.owner.equals(owner), "登录会话不存在或已过期，请重新获取二维码");
        return job;
    }

    public LoginStatusVO status(String owner, String id) { return owned(owner, id).toVO(); }

    public LoginFrameVO frame(String owner, String id) { return owned(owner, id).control.frame(); }

    public void input(String owner, String id, LoginInputDTO input) {
        LoginJob job = owned(owner, id);
        BizException.isTrue(!job.finished() && !job.canceled, "登录会话已结束，请重新获取二维码");
        job.control.submit(input);
    }

    public void cancel(String owner, String id) {
        LoginJob job = owned(owner, id);
        if (!job.finished()) {
            job.canceled = true;
            job.set("canceled", "已关闭");
            job.control.close();
        }
    }

    @PreDestroy
    public void shutdown() {
        jobs.values().forEach(job -> { job.canceled = true; job.control.close(); });
    }

    @Scheduled(fixedDelay = 60_000)
    public void cleanup() {
        long now = System.currentTimeMillis();
        jobs.values().removeIf(j -> j.finished() && now - j.createdAt > KEEP_FINISHED_MS);
    }

    private class LoginJob {
        final String id;
        final String owner;
        final long createdAt = System.currentTimeMillis();
        final long expiresAt = createdAt + Math.max(1, Math.min(1800, props.getDouyin().getLoginTimeoutSeconds())) * 1000L;
        final RemoteLoginControl control = new RemoteLoginControl();
        volatile String status = "starting";
        volatile String message = "正在打开抖音登录页…";
        volatile String qrImage;
        volatile String accountName;
        volatile boolean canceled;
        volatile boolean browserReady;
        volatile boolean ended;

        LoginJob(String id, String owner) {
            this.id = id;
            this.owner = owner;
        }

        boolean finished() {
            return List.of("success", "expired", "failed", "canceled").contains(status);
        }

        LoginStatusVO toVO() {
            return new LoginStatusVO(id, status, message, finished() ? null : qrImage, accountName,
                    browserReady && !finished() && !canceled, expiresAt);
        }

        void set(String status, String message) {
            this.status = status;
            this.message = message;
        }

        void run() {
            try (DouyinSession s = browserFactory.open()) {
                Page page = s.getPage();
                browserReady = true;
                long inspectedAt = 0, lastPopupAttempt = 0;
                try {
                    while (System.currentTimeMillis() < expiresAt) {
                        if (canceled) { set("canceled", "已关闭"); return; }
                        long now = System.currentTimeMillis();
                        control.process(page, now);
                        if (now - inspectedAt >= 800) {
                            inspectedAt = now;
                            if (s.captchaShown()) {
                                qrImage = null;
                                set("verifying", "请直接在下方登录画面中手动完成验证，可用鼠标或触屏拖动");
                            } else {
                                if (s.isLoggedIn()) {
                                    if (onLoggedIn(s)) return;
                                    continue;
                                }
                                String text = visibleText(page);
                                if (text.contains("二维码已失效") || text.contains("二维码已过期")) {
                                    set("expired", "二维码已过期，请点击「刷新二维码」");
                                    return;
                                }
                                if (text.contains("扫码成功") || text.contains("请在手机上确认")) {
                                    set("scanned", "已扫码，请在手机上确认登录");
                                } else if (refreshQr(page) || screenshotPanel(page)) {
                                    set("waiting", "请使用抖音 App 扫描二维码，并在手机上确认登录");
                                } else {
                                    set("waiting", "正在等待登录二维码；也可展开登录页面手动选择扫码登录");
                                    if (now - lastPopupAttempt > 5000) {
                                        lastPopupAttempt = now;
                                        popupLoginDialog(page);
                                    }
                                }
                            }
                        }
                        try { control.capture(page, "verifying".equals(status), now); }
                        catch (RuntimeException captureError) {
                            if (page.isClosed()) throw captureError;
                            log.debug("登录页面更新中，稍后重新截图");
                        }
                        page.waitForTimeout(30);
                    }
                    set("expired", "登录等待超时，请点击「刷新二维码」重新登录");
                } finally {
                    try { control.release(page); } catch (RuntimeException ignored) { }
                }
            } catch (Exception e) {
                if (canceled) set("canceled", "已关闭");
                else {
                    log.warn("扫码登录失败", e);
                    set("failed", "登录失败：" + e.getMessage());
                }
            } finally {
                browserReady = false;
                qrImage = null;
                control.close();
                synchronized (DouyinLoginManager.this) { ended = true; runningJobs--; }
            }
        }

        private void popupLoginDialog(Page page) {
            try {
                if (page.locator(PANEL_SELECTOR).count() > 0 && page.locator(PANEL_SELECTOR).isVisible()) return;
                Locator btn = page.locator("xpath=//p[text() = '登录'] | //button[contains(., '登录')]").first();
                if (btn.count() > 0 && btn.isVisible()) {
                    btn.click(new Locator.ClickOptions().setTimeout(1000));
                }
            } catch (RuntimeException ignored) { /* 页面在切换，保留网页手动操作入口。 */ }
        }

        private boolean refreshQr(Page page) {
            try { return readQr(page); }
            catch (RuntimeException changingPage) { return false; }
        }

        private boolean readQr(Page page) {
            Locator img = page.locator(QR_SELECTOR).first();
            if (img.count() == 0) {
                return false;
            }
            if (!img.isVisible()) return false;
            String src = img.getAttribute("src");
            if (src == null || src.isBlank()) {
                return false;
            }
            if (!src.startsWith("data:")) {
                byte[] png = img.screenshot();
                src = "data:image/png;base64," + Base64.getEncoder().encodeToString(png);
            }
            qrImage = src;
            return true;
        }

        private boolean screenshotPanel(Page page) {
            try { return readPanel(page); }
            catch (RuntimeException changingPage) { return false; }
        }

        private boolean readPanel(Page page) {
            Locator panel = page.locator(PANEL_SELECTOR).first();
            if (panel.count() > 0 && panel.isVisible()) {
                qrImage = "data:image/png;base64," + Base64.getEncoder().encodeToString(panel.screenshot());
                return true;
            }
            return false;
        }

        private boolean onLoggedIn(DouyinSession s) {
            set("scanned", "登录成功，正在保存账号…");
            s.getPage().waitForTimeout(3000);
            if (canceled) return false;
            if (s.captchaShown()) {
                qrImage = null;
                set("verifying", "请在登录画面中手动完成验证");
                return false;
            }
            JsonNode me = s.selfProfile();
            if (canceled) return false;
            String uid = me.path("uid").asText("");
            if (!uid.isBlank()) com.zhishiku.common.util.TextLimits.identifier(uid, 64, "抖音账号标识");
            String name = me.path("nickname").asText("");
            if (name.isBlank()) {
                name = "抖音账号" + (System.currentTimeMillis() % 10000);
            }
            DouyinAccount existed = uid.isBlank() ? null : accountMapper.selectByUid(uid);
            String stateFile = existed != null && !existed.getStateFile().isBlank()
                    ? existed.getStateFile() : "dy_" + id + ".json";
            s.saveState(props.accountPath().resolve(stateFile));

            String avatar = "";
            String avatarUrl = DouyinParser.avatarUrl(me);
            if (!avatarUrl.isBlank()) {
                String rel = "accounts/" + stateFile.replace(".json", ".jpg");
                Path target = props.mediaPath().resolve(rel);
                if (douyinHttp.download(List.of(avatarUrl), target, 100)) {
                    avatar = rel;
                }
            }
            DouyinAccount acc = existed != null ? existed : new DouyinAccount();
            acc.setName(name);
            acc.setUid(uid);
            acc.setAvatar(avatar);
            acc.setStateFile(stateFile);
            if (existed != null) {
                accountMapper.updateLogin(acc);
            } else {
                accountMapper.insert(acc);
            }
            accountName = name;
            set("success", existed != null ? "账号「" + name + "」已重新登录" : "账号「" + name + "」添加成功");
            return true;
        }

        private String visibleText(Page page) {
            try {
                return String.valueOf(page.evaluate("() => document.body?.innerText || ''"));
            } catch (RuntimeException e) {
                return "";
            }
        }
    }
}
