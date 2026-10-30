package com.zhishiku.common.util;

public final class TitleUtils {

    private TitleUtils() {
    }

    public static String shortTitle(String title) {
        String t = title == null || title.isBlank() ? "无标题" : title.replaceAll("\\s+", " ").trim();
        return t.length() > 24 ? TextLimits.label(t, 24) + "…" : t;
    }

    /** 展示用途，不改动原始标题；取第一段、移除话题尾缀，优先保留完整的一句话。 */
    public static String displayTitle(String title) {
        if (title == null || title.isBlank()) return "无标题";
        String first = title.strip().split("\\R", 2)[0].strip();
        String clean = first.replaceAll("(?U)(?<!\\S)#[^\\s#]+(?:#[^\\s#]+)*", " ").replaceAll("(?U)\\s+", " ").strip();
        if (clean.isBlank()) clean = first.replaceAll("(?U)\\s+", " ").strip();
        int space = clean.indexOf(' ');
        if (title.codePointCount(0, title.length()) > 40 && space > 0
                && clean.codePointCount(0, space) >= 4 && clean.codePointCount(0, space) <= 32
                && clean.substring(0, space).matches(".*\\p{IsHan}.*")) return clean.substring(0, space);
        if (clean.codePointCount(0, clean.length()) <= 40) return clean;
        var sentence = java.util.regex.Pattern.compile("[。！？!?；;]").matcher(clean);
        if (sentence.find() && clean.codePointCount(0, sentence.end()) >= 6 && clean.codePointCount(0, sentence.end()) <= 40)
            return clean.substring(0, sentence.end());
        int end = clean.offsetByCodePoints(0, 40);
        String prefix = clean.substring(0, end);
        int boundary = prefix.lastIndexOf(' ');
        if (!prefix.matches(".*\\p{IsHan}.*") && boundary >= 20) prefix = prefix.substring(0, boundary);
        return prefix.stripTrailing() + "…";
    }
}
