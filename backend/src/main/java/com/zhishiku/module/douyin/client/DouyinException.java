package com.zhishiku.module.douyin.client;

import lombok.Getter;

/**
 * 抖音接口异常
 */
@Getter
public class DouyinException extends RuntimeException {

    /** 是否因为账号登录失效（需要换号 / 重新扫码） */
    private final boolean loginExpired;

    public DouyinException(String message) {
        this(message, false);
    }

    public DouyinException(String message, boolean loginExpired) {
        super(message);
        this.loginExpired = loginExpired;
    }
}
