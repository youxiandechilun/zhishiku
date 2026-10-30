package com.zhishiku.module.llm.client;

import lombok.Getter;

/**
 * 模型接口调用失败
 */
@Getter
public class LlmException extends RuntimeException {

    /** HTTP 状态码，网络错误时为 0 */
    private final int status;
    private final long retryAfterMillis;

    public LlmException(int status, String message) {
        this(status, message, null, 0);
    }

    public LlmException(int status, String message, Throwable cause, long retryAfterMillis) {
        super(message, cause);
        this.status = status;
        this.retryAfterMillis = retryAfterMillis;
    }

    public boolean retryable() {
        return status == 0 || status == 408 || status == 429 || status >= 500;
    }
}
