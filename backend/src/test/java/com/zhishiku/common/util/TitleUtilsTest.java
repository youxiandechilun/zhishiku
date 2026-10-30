package com.zhishiku.common.util;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class TitleUtilsTest {
    @Test void displayKeepsAnOpeningSentenceAndRemovesTrailingTopicsAndParagraphs() {
        assertThat(TitleUtils.displayTitle("我的狗屎系统 " + "这是完整的解说文案。".repeat(30))).isEqualTo("我的狗屎系统");
        assertThat(TitleUtils.displayTitle("比别人早一天，就是比别人值钱一天 赚钱有个最简单的方法".repeat(4)))
                .isEqualTo("比别人早一天，就是比别人值钱一天");
        assertThat(TitleUtils.displayTitle("把时间用在真正重要的事情上。" + "后面的完整解说".repeat(20)))
                .isEqualTo("把时间用在真正重要的事情上。");
        assertThat(TitleUtils.displayTitle("一个清晰的标题 #知识分享 #方法\n第二段很长的文案"))
                .isEqualTo("一个清晰的标题");
    }

    @Test void handlesUnicodeEmptyCaptionsAndEnglishWithoutChangingTheSource() {
        String original = "🧠".repeat(50);
        assertThat(TitleUtils.displayTitle(original)).isEqualTo("🧠".repeat(40) + "…");
        assertThat(original).isEqualTo("🧠".repeat(50));
        assertThat(TitleUtils.displayTitle(" #知识分享 #方法 ")).isEqualTo("#知识分享 #方法");
        assertThat(TitleUtils.displayTitle(null)).isEqualTo("无标题");
        assertThat(TitleUtils.displayTitle("  ")).isEqualTo("无标题");
        assertThat(TitleUtils.displayTitle("A practical guide to writing clear titles with readable examples"))
                .isEqualTo("A practical guide to writing clear…");
    }
}
