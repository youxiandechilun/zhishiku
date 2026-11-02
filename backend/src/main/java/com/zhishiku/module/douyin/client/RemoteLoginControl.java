package com.zhishiku.module.douyin.client;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.ScreenshotScale;
import com.microsoft.playwright.options.ScreenshotType;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.module.douyin.dto.LoginInputDTO;
import com.zhishiku.module.douyin.vo.LoginFrameVO;

import java.util.*;
import java.util.concurrent.ArrayBlockingQueue;

/** HTTP 线程只访问缓存和有界队列，Playwright 对象始终留在登录任务线程。 */
final class RemoteLoginControl {
    private static final Set<String> KEYS = Set.of("Tab", "Enter", "Escape", "Space", "Backspace",
            "ArrowLeft", "ArrowRight", "ArrowUp", "ArrowDown", "Home", "End");
    private static final String REGION_SCRIPT = """
            () => {
              const w = innerWidth, h = innerHeight;
              const box = (selector) => {
                for (const el of document.querySelectorAll(selector)) {
                  const r = el.getBoundingClientRect(), s = getComputedStyle(el);
                  if (r.width > 20 && r.height > 20 && s.visibility !== 'hidden' && s.display !== 'none'
                      && r.right > 0 && r.bottom > 0 && r.left < w && r.top < h)
                    return { x:r.x, y:r.y, width:r.width, height:r.height };
                }
              };
              let r = box('#captcha_container');
              if (r && r.width > w * .94 && r.height > h * .94) r = null;
              if (!r) {
                const image = box('#captcha-verify-image');
                if (image) r = {x:image.x-24, y:image.y-80, width:image.width+48, height:image.height+250};
              }
              r ||= box('iframe[src*="captcha"]');
              r ||= box('#login-panel-new');
              r ||= { x:0, y:0, width:w, height:h };
              const x = Math.max(0, Math.floor(r.x-12)), y = Math.max(0, Math.floor(r.y-12));
              return {x, y, width:Math.max(1, Math.min(w, Math.ceil(r.x+r.width+12))-x),
                height:Math.max(1, Math.min(h, Math.ceil(r.y+r.height+12))-y)};
            }
            """;

    record Region(long id, int x, int y, int width, int height) {
        double pageX(double normalized) { return x + normalized * Math.max(0, width - 1); }
        double pageY(double normalized) { return y + normalized * Math.max(0, height - 1); }
        boolean sameBounds(Region other) {
            return other != null && x == other.x && y == other.y && width == other.width && height == other.height;
        }
    }
    private record Pending(Region region, LoginInputDTO input) { }
    private final ArrayBlockingQueue<Pending> inputs = new ArrayBlockingQueue<>(64);
    private volatile Region region;
    private volatile LoginFrameVO frame;
    private volatile boolean closed;
    private volatile long viewerSeenAt;
    private long queuedSequence, processedSequence, frameVersion, viewVersion;
    private long capturedAt, pointerActivityAt;
    private boolean pointerDown;
    private String message = "";

    LoginFrameVO frame() {
        viewerSeenAt = System.currentTimeMillis();
        return frame;
    }

    synchronized void submit(LoginInputDTO input) {
        BizException.isTrue(!closed, "登录会话已结束，请重新获取二维码");
        Region current = BizException.notNull(region, "登录画面尚未就绪，请稍候");
        BizException.isTrue(input.viewId() == current.id(), "登录画面已更新，请在最新画面上重新操作");
        BizException.isTrue(input.sequence() > 0 && input.actions() != null
                && !input.actions().isEmpty() && input.actions().size() <= 24, "登录操作参数无效");
        for (var action : input.actions()) {
            BizException.isTrue(action != null && action.type() != null
                    && Set.of("down", "move", "up", "key").contains(action.type()), "不支持的登录操作");
            if ("key".equals(action.type())) {
                BizException.isTrue(action.key() != null && KEYS.contains(action.key()), "仅支持登录验证所需的按键");
            } else {
                BizException.isTrue(validCoordinate(action.x()) && validCoordinate(action.y()), "登录操作坐标无效");
            }
        }
        if (input.sequence() <= queuedSequence) return; // 网络重发不能重复按下或释放。
        BizException.isTrue(inputs.offer(new Pending(current, input)), "操作正在排队，请稍候再试");
        queuedSequence = input.sequence();
    }

    private static boolean validCoordinate(Double coordinate) {
        return coordinate != null && Double.isFinite(coordinate) && coordinate >= 0 && coordinate <= 1;
    }

    /** 只能由拥有 Page 的任务线程调用。 */
    void process(Page page, long now) {
        for (int count = 0; count < 16; count++) {
            Pending pending = inputs.poll();
            if (pending == null) break;
            if (closed) break;
            if (region == null || pending.region.id() != region.id()) {
                message = "登录页面已切换，请在最新画面上重新操作";
                continue;
            }
            for (var action : pending.input.actions()) {
                if ("key".equals(action.type())) {
                    page.keyboard().press(action.key());
                } else {
                    page.mouse().move(pending.region.pageX(action.x()), pending.region.pageY(action.y()));
                    if ("down".equals(action.type())) {
                        if (pointerDown) page.mouse().up();
                        page.mouse().down();
                        pointerDown = true;
                    } else if ("up".equals(action.type()) && pointerDown) {
                        page.mouse().up();
                        pointerDown = false;
                    }
                    pointerActivityAt = now;
                }
            }
            message = "";
            processedSequence = pending.input.sequence();
        }
        if (pointerDown && now - pointerActivityAt > 5000) release(page);
    }

    void capture(Page page, boolean verifying, long now) {
        if (closed || now - capturedAt < 250 || (!verifying && now - viewerSeenAt > 1800)) return;
        Region next = pointerDown && region != null ? region : detectRegion(page);
        if (!next.sameBounds(region)) next = new Region(++viewVersion, next.x(), next.y(), next.width(), next.height());
        else next = region;
        byte[] bytes = page.screenshot(new Page.ScreenshotOptions().setType(ScreenshotType.JPEG).setQuality(75)
                .setScale(ScreenshotScale.CSS).setClip(next.x(), next.y(), next.width(), next.height()).setTimeout(3000));
        if (closed) return;
        region = next;
        frame = new LoginFrameVO(++frameVersion, next.id(), next.width(), next.height(),
                "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(bytes), processedSequence, message);
        capturedAt = now;
    }

    private Region detectRegion(Page page) {
        Object result = page.evaluate(REGION_SCRIPT);
        if (!(result instanceof Map<?, ?> values)) throw new IllegalStateException("无法读取登录页面尺寸");
        return new Region(0, number(values, "x"), number(values, "y"),
                Math.max(1, number(values, "width")), Math.max(1, number(values, "height")));
    }
    private static int number(Map<?, ?> values, String key) { return ((Number) values.get(key)).intValue(); }

    void release(Page page) {
        if (pointerDown) {
            page.mouse().up();
            pointerDown = false;
        }
    }

    synchronized void close() {
        closed = true;
        inputs.clear();
        frame = null;
        region = null;
    }
}
