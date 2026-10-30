package com.zhishiku.module.setting.service.impl;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.setting.dto.SettingsDTO;
import com.zhishiku.module.setting.entity.SysSetting;
import com.zhishiku.module.setting.mapper.SysSettingMapper;
import com.zhishiku.module.setting.service.SettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Iterator;
import java.util.Map;

/**
 * 参数以「字段名 → 字符串值」存储，读取时与默认值合并
 */
@Service
@RequiredArgsConstructor
public class SettingServiceImpl implements SettingService {

    private final SysSettingMapper settingMapper;

    @Override
    public SettingsDTO get() {
        ObjectNode node = JsonUtils.MAPPER.valueToTree(new SettingsDTO());
        for (SysSetting s : settingMapper.selectAll()) {
            if (node.has(s.getSettingKey())) {
                node.put(s.getSettingKey(), s.getSettingValue());
            }
        }
        return JsonUtils.MAPPER.convertValue(node, SettingsDTO.class);
    }

    @Override
    public SettingsDTO update(SettingsDTO dto) {
        ObjectNode node = JsonUtils.MAPPER.valueToTree(dto);
        Iterator<Map.Entry<String, com.fasterxml.jackson.databind.JsonNode>> it = node.fields();
        while (it.hasNext()) {
            var e = it.next();
            if (!e.getValue().isNull()) {
                settingMapper.upsert(new SysSetting(e.getKey(), e.getValue().asText()));
            }
        }
        return get();
    }
}
