package com.zhishiku.common.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String dataDir = "../data";
    /** ffmpeg / ffprobe 所在目录，留空则从 PATH 查找 */
    private String ffmpegDir = "";
    private Douyin douyin = new Douyin();
    private TaskConf task = new TaskConf();

    public Path dataPath() {
        return Path.of(dataDir).toAbsolutePath().normalize();
    }

    /** 媒体目录：对外通过 /media/** 访问 */
    public Path mediaPath() {
        return dataPath().resolve("media");
    }

    /** 抖音账号登录态目录 */
    public Path accountPath() {
        return dataPath().resolve("accounts");
    }

    @Data
    public static class Douyin {
        /** auto：Windows 使用 Edge，Linux 使用 Playwright Chromium。 */
        private String browserChannel = "auto";
        private boolean headless = true;
        private int maxLoginSessions = 3;
        private int loginTimeoutSeconds = 300;
    }

    @Data
    public static class TaskConf {
        private int fetchConcurrency = 1;
        private int distillConcurrency = 2;
    }
}
