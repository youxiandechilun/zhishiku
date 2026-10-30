package com.zhishiku.common.media;

import com.zhishiku.common.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

import java.io.IOException;
import java.nio.file.Path;

/**
 * 媒体文件目录约定（都在 data/media 下，前端通过 /media/相对路径 访问）：
 * <pre>
 * creators/{creatorId}/avatar.jpg
 * videos/{awemeId}/cover.jpg | video.mp4 | audio.wav（临时） | transcripts/ | images/ | frames/
 * </pre>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MediaStore {

    private final AppProperties props;

    public Path abs(String rel) {
        return props.mediaPath().resolve(rel);
    }

    public String rel(Path abs) {
        return props.mediaPath().relativize(abs).toString().replace('\\', '/');
    }

    public Path creatorDir(Long creatorId) {
        return props.mediaPath().resolve("creators").resolve(String.valueOf(creatorId));
    }

    public Path videoDir(String awemeId) {
        return props.mediaPath().resolve("videos").resolve(awemeId);
    }

    public void deleteQuietly(Path dir) {
        try {
            FileSystemUtils.deleteRecursively(dir);
        } catch (IOException e) {
            log.warn("删除目录失败 {}：{}", dir, e.getMessage());
        }
    }
}
