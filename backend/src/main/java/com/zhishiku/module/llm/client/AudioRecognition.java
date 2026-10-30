package com.zhishiku.module.llm.client;

/** 用音频中未出现在提示词里的内容判断语音识别是否真正生效。 */
public final class AudioRecognition {
    private AudioRecognition() {}
    public static boolean passes(String reply) {
        if (reply == null) return false;
        String normalized = reply.replaceAll("[\\s\\p{P}]", "");
        String digits = "零一二三四五六七八九";
        for (int i = 0; i < digits.length(); i++) normalized = normalized.replace(digits.charAt(i), (char) ('0' + i));
        return normalized.contains("蓝色台灯") && normalized.contains("橙色雨伞") && normalized.contains("5829");
    }
}
