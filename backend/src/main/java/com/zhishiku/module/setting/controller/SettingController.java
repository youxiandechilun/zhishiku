package com.zhishiku.module.setting.controller;

import com.zhishiku.common.result.R;
import com.zhishiku.module.setting.dto.SettingsDTO;
import com.zhishiku.module.setting.service.SettingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 分析参数
 */
@RestController
@RequestMapping("/api/settings")
@RequiredArgsConstructor
public class SettingController {

    private final SettingService settingService;

    @GetMapping
    public R<SettingsDTO> get() {
        return R.ok(settingService.get());
    }

    @PutMapping
    public R<SettingsDTO> update(@Valid @RequestBody SettingsDTO dto) {
        return R.ok(settingService.update(dto));
    }
}
