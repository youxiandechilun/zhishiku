package com.zhishiku.module.douyin.client;

// 扫码登录流程参考 MediaCrawler media_platform/douyin/login.py
// Copyright (c) 2025 relakkes@gmail.com — NON-COMMERCIAL LEARNING LICENSE 1.1
// 说明：未移植其滑块验证码自动破解逻辑，遇到验证时由用户在浏览器窗口中手动完成。

import com.fasterxml.jackson.databind.JsonNode;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.zhishiku.common.config.AppProperties;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.module.douyin.entity.DouyinAccount;
import com.zhishiku.module.douyin.mapper.DouyinAccountMapper;
import com.zhishiku.module.douyin.vo.LoginStatusVO;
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

    private static final int MAX_SESSIONS = 3;
    /** 包含手动拼图验证的时间 */
    private static final long LOGIN_TIMEOUT_MS = 300_000;
    private static final long KEEP_FINISHED_MS = 10 * 60_000;
    private static final String QR_SELECTOR = "#animate_qrcode_container img";
    private static final String PANEL_SELECTOR = "#login-panel-new";

    private final AppProperties props;
    private final DouyinAccountMapper accountMapper;
    private final DouyinHttp douyinHttp;
    private final Map<String, LoginJob> jobs = new ConcurrentHashMap<>();

    /**
     * @param showWindow true 时弹出真实浏览器窗口，便于手动完成安全验证
     */
    public LoginStatusVO start(boolean showWindow) {
        long active = jobs.values().stream().filter(j -> !j.finished()).count();
        BizException.isTrue(active < MAX_SESSIONS, "同时进行的扫码登录太多，请先完成或关闭其他二维码");
        LoginJob job = new LoginJob(UUID.randomUUID().toString().replace("-", ""), showWindow);
        jobs.put(job.id, job);
        Thread t = new Thread(job::run, "douyin-login-" + job.id.substring(0, 6));
        t.setDaemon(true);
        t.start();
        return job.toVO();
    }

    public LoginStatusVO status(String id) {
        return BizException.notNull(jobs.get(id), "登录会话不存在或已过期，请重新获取二维码").toVO();
    }

    public void cancel(String id) {
        LoginJob job = jobs.get(id);
        if (job != null) {
            job.canceled = true;
        }
    }

    @Scheduled(fixedDelay = 60_000)
    public void cleanup() {
        long now = System.currentTimeMillis();
        jobs.values().removeIf(j -> j.finished() && now - j.createdAt > KEEP_FINISHED_MS);
    }

    private class LoginJob {
        final String id;
        final boolean showWindow;
        final long createdAt = System.currentTimeMillis();
        volatile String status = "starting";
        volatile String message = "正在打开抖音登录页…";
        volatile String qrImage;
        volatile String accountName;
        volatile boolean canceled;
        boolean debugSaved;

        LoginJob(String id, boolean showWindow) {
            this.id = id;
            this.showWindow = showWindow;
        }

        boolean finished() {
            return List.of("success", "expired", "failed", "canceled", "need_verify").contains(status);
        }

        LoginStatusVO toVO() {
            return new LoginStatusVO(id, status, message, qrImage, accountName);
        }

        void set(String status, String message) {
            this.status = status;
            this.message = message;
        }

        void run() {
            boolean headless = !showWindow && props.getDouyin().isHeadless();
            try (DouyinSession s = DouyinSession.open(props.getDouyin().getBrowserChannel(), headless, null)) {
                Page page = s.getPage();
                popupLoginDialog(page);
                long deadline = System.currentTimeMillis() + LOGIN_TIMEOUT_MS;
                long qrMissingSince = System.currentTimeMillis();
                while (System.currentTimeMillis() < deadline) {
                    if (canceled) {
                        set("canceled", "已关闭");
                        return;
                    }
                    if (s.isLoggedIn()) {
                        onLoggedIn(s);
                        return;
                    }
                    String html = safeContent(page);
                    if (html.contains("二维码已失效") || html.contains("二维码已过期")) {
                        set("expired", "二维码已过期，请点击「刷新二维码」");
                        return;
                    }
                    if (s.captchaShown()) {
                        if (!showWindow) {
                            debugShot(page, "verify");
                            set("need_verify", "抖音弹出了拼图验证，请勾选「显示浏览器窗口」后点「刷新二维码」，在弹出的窗口里手动完成拼图");
                            return;
                        }
                        set("verifying", "抖音弹出了拼图验证：请在弹出的 Edge 窗口里拖动滑块完成拼图，完成后这里会显示二维码");
                    } else if (html.contains("扫码成功") || html.contains("请在手机上确认")) {
                        set("scanned", "已扫码，请在手机上点击确认登录");
                    } else if (refreshQr(page)) {
                        qrMissingSince = System.currentTimeMillis();
                        if (!"scanned".equals(status)) {
                            set("waiting", "请使用抖音 App 扫码登录");
                        }
                    } else if ("verifying".equals(status)) {
                        // 拼图刚完成，登录框可能还没弹出
                        popupLoginDialog(page);
                        qrMissingSince = System.currentTimeMillis();
                    } else if (System.currentTimeMillis() - qrMissingSince > 15_000 && qrImage == null) {
                        // 页面结构变化找不到二维码图片时，截取整个登录面板
                        if (!screenshotPanel(page) && !debugSaved) {
                            debugSaved = true;
                            debugShot(page, "noqr");
                        }
                    }
                    page.waitForTimeout(1000);
                }
                if (qrImage == null) {
                    debugShot(page, "noqr");
                }
                set("expired", "等待超时，请点击「刷新二维码」");
            } catch (Exception e) {
                log.warn("扫码登录失败", e);
                set("failed", "登录失败：" + e.getMessage());
            }
        }

        private void popupLoginDialog(Page page) {
            try {
                page.waitForSelector(PANEL_SELECTOR, new Page.WaitForSelectorOptions().setTimeout(10_000));
            } catch (RuntimeException e) {
                Locator btn = page.locator("xpath=//p[text() = '登录'] | //button[contains(., '登录')]").first();
                if (btn.count() > 0) {
                    btn.click();
                    page.waitForTimeout(1500);
                }
            }
        }

        private boolean refreshQr(Page page) {
            Locator img = page.locator(QR_SELECTOR).first();
            if (img.count() == 0) {
                return false;
            }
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
            Locator panel = page.locator(PANEL_SELECTOR).first();
            if (panel.count() > 0 && panel.isVisible()) {
                qrImage = "data:image/png;base64," + Base64.getEncoder().encodeToString(panel.screenshot());
                set("waiting", "请使用抖音 App 扫描下图中的二维码");
                return true;
            }
            return false;
        }

        /** 异常状态时保存页面截图到 data/tmp，便于排查 */
        private void debugShot(Page page, String tag) {
            try {
                Path p = props.dataPath().resolve("tmp").resolve("login-" + tag + "-" + id.substring(0, 6) + ".png");
                java.nio.file.Files.createDirectories(p.getParent());
                page.screenshot(new Page.ScreenshotOptions().setPath(p).setFullPage(false));
                log.info("扫码登录 {}，页面截图：{}", tag, p);
            } catch (RuntimeException | java.io.IOException e) {
                log.debug("保存截图失败：{}", e.getMessage());
            }
        }

        private void onLoggedIn(DouyinSession s) {
            set("scanned", "登录成功，正在保存账号…");
            s.getPage().waitForTimeout(3000);
            JsonNode me = s.selfProfile();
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
        }

        private String safeContent(Page page) {
            try {
                return page.content();
            } catch (RuntimeException e) {
                return "";
            }
        }
    }
}
