package com.zhishiku.module.douyin.client;

import com.microsoft.playwright.*;
import com.zhishiku.common.config.AppProperties;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.module.douyin.dto.LoginInputDTO;
import com.zhishiku.module.douyin.mapper.DouyinAccountMapper;
import org.junit.jupiter.api.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.concurrent.atomic.AtomicReference;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DouyinLoginManagerTest {
    AppProperties props;
    DouyinAccountMapper mapper;
    DouyinHttp http;
    DouyinLoginBrowserFactory factory;
    DouyinSession session;
    Page page;
    Mouse mouse;
    DouyinLoginManager manager;

    @BeforeEach void setup() {
        props = new AppProperties(); props.getDouyin().setMaxLoginSessions(1);
        mapper = mock(DouyinAccountMapper.class); http = mock(DouyinHttp.class);
        factory = mock(DouyinLoginBrowserFactory.class); session = mock(DouyinSession.class);
        page = mock(Page.class); mouse = mock(Mouse.class);
        when(factory.open()).thenReturn(session); when(session.getPage()).thenReturn(page); when(page.mouse()).thenReturn(mouse);
        when(session.captchaShown()).thenReturn(true);
        when(page.evaluate(anyString())).thenReturn(Map.of("x", 20, "y", 40, "width", 401, "height", 301));
        when(page.screenshot(any(Page.ScreenshotOptions.class))).thenReturn(new byte[]{1, 2, 3});
        doAnswer(call -> { Thread.sleep(5); return null; }).when(page).waitForTimeout(anyDouble());
        manager = new DouyinLoginManager(props, mapper, http, factory);
    }
    @AfterEach void shutdown() { manager.shutdown(); }
    private static void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + 3_000_000_000L;
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) Thread.sleep(10);
        assertThat(condition.getAsBoolean()).isTrue();
    }

    @Test void captchaKeepsSameSessionAliveAndInputNeverTouchesBrowserFromHttpThread() throws Exception {
        String id = manager.start("owner-a").sessionId();
        await(() -> "verifying".equals(manager.status("owner-a", id).status()));
        await(() -> manager.frame("owner-a", id) != null);
        assertThat(manager.start("owner-a").sessionId()).isEqualTo(id);
        AtomicReference<String> pointerThread = new AtomicReference<>();
        doAnswer(call -> { pointerThread.set(Thread.currentThread().getName()); return null; }).when(mouse).down();
        manager.input("owner-a", id, new LoginInputDTO(manager.frame("owner-a", id).viewId(), 1,
                List.of(new LoginInputDTO.Action("down", .2, .3, null))));
        await(() -> pointerThread.get() != null);
        assertThat(pointerThread.get()).startsWith("douyin-login-");
        assertThat(manager.status("owner-a", id).status()).isEqualTo("verifying");
        assertThat(manager.status("owner-a", id).interactive()).isTrue();
        manager.cancel("owner-a", id);
        verify(session, timeout(2000)).close();
        assertThat(manager.frame("owner-a", id)).isNull();
        verify(mouse).up(); verifyNoInteractions(mapper, http);
    }

    @Test void anotherBrowserCannotReadControlOrCancelTheSession() throws Exception {
        String id = manager.start("owner-a").sessionId();
        await(() -> "verifying".equals(manager.status("owner-a", id).status()));
        assertThatThrownBy(() -> manager.status("owner-b", id)).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> manager.frame("owner-b", id)).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> manager.input("owner-b", id, null)).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> manager.cancel("owner-b", id)).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> manager.start("owner-b")).isInstanceOf(BizException.class).hasMessageContaining("太多");
        manager.cancel("owner-a", id); verify(session, timeout(2000)).close();
    }

    @Test void timeoutClosesBrowserWithoutSavingAnAccount() throws Exception {
        props.getDouyin().setLoginTimeoutSeconds(1);
        String id = manager.start("owner-a").sessionId();
        await(() -> "expired".equals(manager.status("owner-a", id).status()));
        verify(session, timeout(2000)).close();
        assertThat(manager.status("owner-a", id).interactive()).isFalse();
        assertThat(manager.frame("owner-a", id)).isNull();
        verifyNoInteractions(mapper, http);
    }

    @Test void failedLaunchReleasesCapacityAndRetainsActionableStatus() throws Exception {
        when(factory.open()).thenThrow(new IllegalStateException("浏览器未安装"));
        String id = manager.start("owner-a").sessionId();
        await(() -> "failed".equals(manager.status("owner-a", id).status()));
        assertThat(manager.status("owner-a", id).message()).contains("浏览器未安装");
        await(() -> { try { manager.start("owner-b"); return true; } catch (BizException busy) { return false; } });
        verifyNoInteractions(mapper, http);
    }

    @Test void autoChannelSupportsWindowsAndLinuxWithoutChangingExplicitChoices() {
        assertThat(DouyinSession.resolveChannel("chrome")).isEqualTo("chrome");
        assertThat(DouyinSession.resolveChannel("")).isEmpty();
        assertThat(DouyinSession.resolveChannel("auto")).isEqualTo(
                System.getProperty("os.name").startsWith("Windows") ? "msedge" : "");
    }

    @Test void manualVerificationCanFinishInTheSameSessionAndSaveTheExistingLoginFormat() throws Exception {
        String id = manager.start("owner-a").sessionId();
        await(() -> "verifying".equals(manager.status("owner-a", id).status()));
        when(session.selfProfile()).thenReturn(com.zhishiku.common.util.JsonUtils.parse("{\"uid\":\"12345\",\"nickname\":\"测试账号\"}"));
        when(session.isLoggedIn()).thenReturn(true);
        when(session.captchaShown()).thenReturn(false);
        await(() -> "success".equals(manager.status("owner-a", id).status()));
        verify(mapper).insert(argThat(account -> "12345".equals(account.getUid()) && account.getStateFile().startsWith("dy_")));
        verify(session).saveState(argThat(path -> path.getFileName().toString().equals("dy_" + id + ".json")));
        assertThat(manager.status("owner-a", id).accountName()).isEqualTo("测试账号");
        assertThat(manager.status("owner-a", id).qrImage()).isNull();
        verify(session, timeout(2000)).close();
        assertThat(manager.frame("owner-a", id)).isNull();
    }

    @Test void aQrElementBeingReplacedDoesNotDiscardTheLoginSession() throws Exception {
        when(session.captchaShown()).thenReturn(false);
        Locator qr = mock(Locator.class);
        when(page.locator("#animate_qrcode_container img")).thenReturn(qr);
        when(qr.first()).thenReturn(qr); when(qr.count()).thenReturn(1); when(qr.isVisible()).thenReturn(true);
        when(qr.getAttribute("src")).thenThrow(new PlaywrightException("Element was detached"));
        String id = manager.start("owner-a").sessionId();
        await(() -> "waiting".equals(manager.status("owner-a", id).status()));
        assertThat(manager.status("owner-a", id).interactive()).isTrue();
        manager.cancel("owner-a", id);
        verify(session, timeout(2000)).close();
        verifyNoInteractions(mapper, http);
    }
}
