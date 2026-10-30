package com.zhishiku.module.llm.client;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
class AudioRecognitionTest {
    @Test void requiresActualPhraseAndNumbersRatherThanAnySuccessfulTextResponse() {
        assertThat(AudioRecognition.passes("我没有收到音频，无法听到或转录。")).isFalse();
        assertThat(AudioRecognition.passes("一段持续的提示音，没有口播。")).isFalse();
        assertThat(AudioRecognition.passes("蓝色台灯旁边有七把橙色雨伞，核对数字是1234。")).isFalse();
        assertThat(AudioRecognition.passes("蓝色台灯旁边有七把橙色雨伞，今天的核对数字是五八二九。")).isTrue();
        assertThat(AudioRecognition.passes("蓝色台灯旁边有7把橙色雨伞，今天的核对数字是 5829。")).isTrue();
    }
}
