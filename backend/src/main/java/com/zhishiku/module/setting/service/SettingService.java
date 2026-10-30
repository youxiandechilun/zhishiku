package com.zhishiku.module.setting.service;

import com.zhishiku.module.setting.dto.SettingsDTO;

public interface SettingService {

    SettingsDTO get();

    SettingsDTO update(SettingsDTO dto);
}
