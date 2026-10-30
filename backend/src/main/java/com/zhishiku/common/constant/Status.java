package com.zhishiku.common.constant;

/**
 * 通用状态码
 */
public final class Status {
    public static final String PENDING = "pending";
    public static final String RUNNING = "running";
    public static final String SUCCESS = "success";
    public static final String FAILED = "failed";
    public static final String CANCELED = "canceled";

    /** 视频分析状态 */
    public static final String NONE = "none";
    public static final String QUEUED = "queued";
    public static final String DONE = "done";

    /** 博主拉取状态 */
    public static final String FETCHING = "fetching";

    /** 抖音账号状态 */
    public static final String VALID = "valid";
    public static final String INVALID = "invalid";

    private Status() {
    }
}
