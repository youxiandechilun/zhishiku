package com.zhishiku.common.dto;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/** 批量操作的 ID 列表 */
@Data
public class IdsDTO {
    @NotEmpty(message = "请至少选择一条记录")
    private List<Long> ids;
}
