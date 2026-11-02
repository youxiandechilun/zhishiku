package com.zhishiku.module.douyin.vo;

/** 内存中的登录画面；viewId 标识坐标系，version 标识画面更新。 */
public record LoginFrameVO(long version, long viewId, int width, int height,
                           String image, long processedSequence, String message) { }
