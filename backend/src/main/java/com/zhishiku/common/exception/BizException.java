package com.zhishiku.common.exception;

/**
 * 业务异常：消息会直接展示给用户，请使用中文
 */
public class BizException extends RuntimeException {

    public BizException(String message) {
        super(message);
    }

    public BizException(String message, Throwable cause) {
        super(message, cause);
    }

    public static void isTrue(boolean condition, String message) {
        if (!condition) {
            throw new BizException(message);
        }
    }

    public static <T> T notNull(T obj, String message) {
        if (obj == null) {
            throw new BizException(message);
        }
        return obj;
    }
}
