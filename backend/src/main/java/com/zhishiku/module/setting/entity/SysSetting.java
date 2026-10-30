package com.zhishiku.module.setting.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 系统参数 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SysSetting {
    private String settingKey;
    private String settingValue;
}
