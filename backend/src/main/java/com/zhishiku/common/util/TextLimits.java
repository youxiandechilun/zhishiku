package com.zhishiku.common.util;

import com.zhishiku.common.exception.BizException;

/** 内容字段保存原文；有限长度的标识和界面名称单独处理。 */
public final class TextLimits {
    public static final int CONTENT_CHARS = 2_000_000;
    public static final int MODEL_ID_CHARS = 512;

    private TextLimits() { }

    /** 与 Java / HTML maxlength 一致的 UTF-16 上限，避免截断半个表情字符。 */
    public static String label(String value, int max) {
        if (value == null) return "";
        if (value.length() <= max) return value;
        int end = max;
        if (end > 0 && Character.isHighSurrogate(value.charAt(end - 1))) end--;
        return value.substring(0, end);
    }

    /** 标识参与查询和唯一索引，超限必须明确拒绝，不能截短成另一个标识。 */
    public static String identifier(String value, int max, String field) {
        BizException.isTrue(value != null && !value.isBlank() && value.codePointCount(0, value.length()) <= max,
                field + "无效，长度须为 1–" + max + " 个字符");
        return value;
    }
}
