package com.zhishiku.module.douyin.client;

import com.zhishiku.common.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DouyinLoginBrowserFactory {
    private final AppProperties props;

    /** 在登录任务线程内创建，后续读写、截图和关闭均由该线程完成。 */
    public DouyinSession open() {
        DouyinSession session = DouyinSession.open(props.getDouyin().getBrowserChannel(),
                props.getDouyin().isHeadless(), null);
        try {
            session.getPage().setViewportSize(1100, 800);
            session.getPage().setDefaultTimeout(3000);
            return session;
        } catch (RuntimeException e) {
            session.close();
            throw e;
        }
    }
}
