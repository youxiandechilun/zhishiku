package com.zhishiku.module.douyin.client;

import com.microsoft.playwright.*;
import com.zhishiku.module.douyin.dto.LoginInputDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;

/** 独立的普通拖动控件，不访问抖音，不求解验证码，不加载任何账号。 */
@EnabledIfSystemProperty(named = "zhishiku.browser-test", matches = "true")
class RemoteLoginBrowserTest {
    @Test void headlessBrowserUsesTheSameRenderedPageForSnapshotsAndManualInput() {
        try (Playwright playwright = Playwright.create(new Playwright.CreateOptions()
                .setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")))) {
            var launch = new BrowserType.LaunchOptions().setHeadless(true);
            String channel = DouyinSession.resolveChannel(System.getProperty("zhishiku.browser-channel", "auto"));
            if (!channel.isBlank()) launch.setChannel(channel);
            try (Browser browser = playwright.chromium().launch(launch)) {
                Page page = browser.newPage(new Browser.NewPageOptions().setViewportSize(1100, 800));
                page.setContent("""
                        <style>body{margin:0}#login-panel-new{position:absolute;left:100px;top:80px;width:500px;height:400px;background:#f5f5f5}
                        #handle{position:absolute;left:40px;top:200px;width:40px;height:40px;background:#409eff;touch-action:none}</style>
                        <div id="login-panel-new"><button id="handle">Drag</button><p id="result">ready</p></div>
                        <script>
                        let dragging=false;
                        handle.onpointerdown=e=>{dragging=true;handle.setPointerCapture(e.pointerId)};
                        handle.onpointermove=e=>{if(dragging)handle.style.left=(e.clientX-120)+'px'};
                        handle.onpointerup=e=>{dragging=false;result.textContent='released:'+Math.round(e.clientX)};
                        </script>
                        """);
                RemoteLoginControl control = new RemoteLoginControl();
                long now = System.currentTimeMillis();
                control.frame(); control.capture(page, false, now);
                var frame = control.frame();
                assertThat(frame.image()).startsWith("data:image/jpeg;base64,");
                // 裁剪区域含 12px 边距；原始页面上 handle 中心在 (160,300)。
                double x = (160.0 - 88) / (frame.width() - 1), y = (300.0 - 68) / (frame.height() - 1);
                control.submit(new LoginInputDTO(frame.viewId(), 1, List.of(new LoginInputDTO.Action("down", x, y, null))));
                control.process(page, now + 10);
                control.submit(new LoginInputDTO(frame.viewId(), 2, List.of(
                        new LoginInputDTO.Action("move", .65, y, null), new LoginInputDTO.Action("up", .65, y, null))));
                control.process(page, now + 100);
                assertThat(page.locator("#result").textContent()).startsWith("released:");
                assertThat(Double.parseDouble(page.locator("#handle").evaluate("e=>parseFloat(e.style.left)").toString())).isGreaterThan(150);
                control.capture(page, false, now + 300);
                assertThat(control.frame().processedSequence()).isEqualTo(2);
                control.close();
            }
        }
    }
}
