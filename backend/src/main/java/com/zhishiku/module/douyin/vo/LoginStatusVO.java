package com.zhishiku.module.douyin.vo;

/**
 * 扫码登录会话状态
 *
 * @param status  starting / waiting / scanned / need_verify / success / expired / failed / canceled
 * @param qrImage 二维码图片（data URL），可能为空
 */
public record LoginStatusVO(String sessionId, String status, String message, String qrImage, String accountName) {
}
