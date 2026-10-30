package com.zhishiku.module.llm.vo;

/**
 * 模型连通性 / 音频能力测试结果
 */
public record ModelTestVO(boolean success, String message, long costMs) {
}
