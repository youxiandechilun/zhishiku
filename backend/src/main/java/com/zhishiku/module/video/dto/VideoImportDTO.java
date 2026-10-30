package com.zhishiku.module.video.dto;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
@Data
public class VideoImportDTO {
    @NotBlank(message = "请粘贴抖音作品分享链接")
    private String url;
    private Long creatorId;
    private Long trackId;
}
