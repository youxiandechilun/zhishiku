package com.zhishiku.module.task.vo;

import com.zhishiku.module.task.entity.Task;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class TaskVO extends Task {
    private String creatorNickname;
}
