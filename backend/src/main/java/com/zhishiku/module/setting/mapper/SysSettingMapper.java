package com.zhishiku.module.setting.mapper;

import com.zhishiku.module.setting.entity.SysSetting;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface SysSettingMapper {

    @Select("SELECT setting_key, setting_value FROM sys_setting")
    List<SysSetting> selectAll();

    @Insert("INSERT INTO sys_setting (setting_key, setting_value) VALUES (#{settingKey}, #{settingValue}) "
            + "ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value)")
    int upsert(SysSetting setting);
}
