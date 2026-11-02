package com.zhishiku.module.douyin.vo;

/**
 * 扫码登录会话状态
 *
 * @param status starting / waiting / scanned / verifying / success / expired / failed / canceled
 * @param qrImage 二维码图片（data URL），可能为空
 */
public record LoginStatusVO(String sessionId, String status, String message, String qrImage, String accountName,
                            boolean interactive, long expiresAt) {
}
