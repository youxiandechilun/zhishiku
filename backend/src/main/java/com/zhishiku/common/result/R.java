package com.zhishiku.common.result;

import lombok.Data;

/**
 * 统一返回体
 */
@Data
public class R<T> {

    public static final int SUCCESS = 200;
    public static final int FAIL = 500;

    private int code;
    private String msg;
    private T data;

    public static <T> R<T> ok() {
        return ok(null);
    }

    public static <T> R<T> ok(T data) {
        R<T> r = new R<>();
        r.code = SUCCESS;
        r.msg = "操作成功";
        r.data = data;
        return r;
    }

    public static <T> R<T> fail(String msg) {
        return fail(FAIL, msg);
    }

    public static <T> R<T> fail(int code, String msg) {
        R<T> r = new R<>();
        r.code = code;
        r.msg = msg;
        return r;
    }
}
