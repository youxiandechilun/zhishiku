package com.zhishiku.module.douyin.client;

import com.microsoft.playwright.*;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.module.douyin.dto.LoginInputDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RemoteLoginControlTest {
    Page page;
    Mouse mouse;
    Keyboard keyboard;
    RemoteLoginControl control;
    long now;

    @BeforeEach void ready() {
        page = mock(Page.class); mouse = mock(Mouse.class); keyboard = mock(Keyboard.class);
        when(page.mouse()).thenReturn(mouse); when(page.keyboard()).thenReturn(keyboard);
        when(page.evaluate(anyString())).thenReturn(Map.of("x", 100, "y", 80, "width", 501, "height", 401));
        when(page.screenshot(any(Page.ScreenshotOptions.class))).thenReturn(new byte[]{1, 2, 3});
        control = new RemoteLoginControl(); now = System.currentTimeMillis();
        control.frame(); control.capture(page, false, now);
    }

    private void submit(long sequence, LoginInputDTO.Action... actions) {
        control.submit(new LoginInputDTO(control.frame().viewId(), sequence, List.of(actions)));
    }
    private static LoginInputDTO.Action action(String type, double x, double y) {
        return new LoginInputDTO.Action(type, x, y, null);
    }

    @Test void requestThreadsOnlyQueueAndWorkerReplaysScaledDragInOrder() throws Exception {
        var callsFrom = new ArrayList<String>();
        doAnswer(call -> { callsFrom.add(Thread.currentThread().getName()); return null; }).when(mouse).move(anyDouble(), anyDouble());
        submit(1, action("down", .2, .5), action("move", .6, .55), action("up", 1, 1));
        verifyNoInteractions(mouse);
        Thread worker = new Thread(() -> control.process(page, now + 10), "owning-login-worker");
        worker.start(); worker.join(2000);
        assertThat(worker.isAlive()).isFalse();
        var ordered = inOrder(mouse);
        ordered.verify(mouse).move(200, 280); ordered.verify(mouse).down();
        ordered.verify(mouse).move(400, 300); ordered.verify(mouse).move(600, 480); ordered.verify(mouse).up();
        assertThat(callsFrom).containsOnly("owning-login-worker");
        control.capture(page, false, now + 300);
        assertThat(control.frame().processedSequence()).isEqualTo(1);
    }

    @Test void freezesCropDuringDragAndRejectsOldCoordinateSystemsAfterPageChanges() {
        long originalView = control.frame().viewId();
        submit(1, action("down", .1, .2)); control.process(page, now + 10);
        when(page.evaluate(anyString())).thenReturn(Map.of("x", 200, "y", 100, "width", 401, "height", 301));
        control.capture(page, false, now + 300);
        assertThat(control.frame().viewId()).isEqualTo(originalView);
        submit(2, action("up", .8, .2)); control.process(page, now + 310);
        control.capture(page, false, now + 600);
        assertThat(control.frame().viewId()).isNotEqualTo(originalView);
        assertThatThrownBy(() -> control.submit(new LoginInputDTO(originalView, 3, List.of(action("down", .1, .2)))))
                .isInstanceOf(BizException.class).hasMessageContaining("更新");
    }

    @Test void refusesScriptsOutOfBoundsNonFiniteCoordinatesAndArbitraryKeyboardCommands() {
        for (var invalid : List.of(action("move", Double.NaN, .2), action("up", 1.01, .2),
                action("evaluate", .2, .3), new LoginInputDTO.Action("key", null, null, "Control+L"),
                new LoginInputDTO.Action("move", null, .2, null), new LoginInputDTO.Action("key", null, null, null))) {
            assertThatThrownBy(() -> submit(1, invalid)).isInstanceOf(BizException.class);
        }
        verifyNoInteractions(mouse, keyboard);
    }

    @Test void duplicateRequestsDoNotRepeatPointerDownAndAllowedKeysAreForwarded() {
        submit(1, action("down", .1, .2)); submit(1, action("down", .1, .2));
        submit(2, new LoginInputDTO.Action("key", null, null, "Enter"));
        control.process(page, now + 10);
        verify(mouse, times(1)).down(); verify(keyboard).press("Enter");
    }

    @Test void releasesPointerAfterConnectionStopsAndClearsImagesOnClose() {
        submit(1, action("down", .1, .2)); control.process(page, now + 10);
        control.process(page, now + 5011); verify(mouse).up();
        control.close(); assertThat(control.frame()).isNull();
        assertThatThrownBy(() -> control.submit(new LoginInputDTO(1, 2, List.of(action("move", .5, .5)))))
                .isInstanceOf(BizException.class).hasMessageContaining("结束");
    }

    @Test void inputQueueIsBoundedAndCanResumeAfterWorkerDrainsIt() {
        for (int i = 1; i <= 64; i++) submit(i, action("move", .1, .2));
        assertThatThrownBy(() -> submit(65, action("move", .1, .2))).isInstanceOf(BizException.class).hasMessageContaining("排队");
        control.process(page, now + 10);
        assertThatCode(() -> submit(65, action("up", .1, .2))).doesNotThrowAnyException();
    }

    @Test void failedScreenshotDoesNotExposeANewInputCoordinateSystem() {
        control = new RemoteLoginControl(); control.frame();
        when(page.screenshot(any(Page.ScreenshotOptions.class))).thenThrow(new PlaywrightException("navigating"));
        assertThatThrownBy(() -> control.capture(page, false, now)).isInstanceOf(PlaywrightException.class);
        assertThat(control.frame()).isNull();
        assertThatThrownBy(() -> control.submit(new LoginInputDTO(1, 1, List.of(action("down", .1, .2)))))
                .isInstanceOf(BizException.class).hasMessageContaining("尚未就绪");
    }
}
