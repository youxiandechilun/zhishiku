package com.zhishiku.module.creation.vo;

import com.zhishiku.module.creation.entity.Creation;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class CreationVO extends Creation {
    private String skillName;
    private Long creatorId;
    private String creatorNickname;
}
