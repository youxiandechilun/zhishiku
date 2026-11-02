package com.zhishiku.module.douyin.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

/** 仅转发用户在登录画面内的操作，不接受脚本、地址或浏览器命令。 */
public record LoginInputDTO(
        @Positive long viewId,
        @Positive long sequence,
        @NotNull @Size(min = 1, max = 24) List<@Valid Action> actions) {
    public record Action(
            @NotNull @Pattern(regexp = "down|move|up|key") String type,
            @DecimalMin("0.0") @DecimalMax("1.0") Double x,
            @DecimalMin("0.0") @DecimalMax("1.0") Double y,
            @Size(max = 20) String key) { }
}
