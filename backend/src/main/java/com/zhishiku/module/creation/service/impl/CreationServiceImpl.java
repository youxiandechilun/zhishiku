package com.zhishiku.module.creation.service.impl;

import com.zhishiku.common.exception.BizException;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.module.creation.dto.CreateDTO;
import com.zhishiku.module.creation.dto.CreationQuery;
import com.zhishiku.module.creation.entity.Creation;
import com.zhishiku.module.creation.mapper.CreationMapper;
import com.zhishiku.module.creation.service.CreationService;
import com.zhishiku.module.creation.vo.CreationVO;
import com.zhishiku.module.llm.client.LlmClient;
import com.zhishiku.module.llm.client.LlmException;
import com.zhishiku.module.llm.client.LlmRequest;
import com.zhishiku.module.llm.client.LlmResponse;
import com.zhishiku.module.llm.prompt.PromptTemplates;
import com.zhishiku.module.llm.service.LlmModelService;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.skill.vo.SkillVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class CreationServiceImpl implements CreationService {

    private final CreationMapper creationMapper;
    private final SkillMapper skillMapper;
    private final LlmModelService modelService;
    private final LlmClient llmClient;
    private final PromptTemplates prompts;

    @Override
    public CreationVO create(CreateDTO dto) {
        ActiveModelVO model = modelService.requireActive();
        SkillVO skill = BizException.notNull(skillMapper.selectVOById(dto.getSkillId()), "技能不存在");
        StringBuilder user = new StringBuilder();
        user.append("# 创作技能\n\n").append(skill.getContent()).append("\n\n# 本次创作\n\n")
                .append("- 选题：").append(dto.getTopic().trim()).append('\n');
        if (dto.getDuration() != null) {
            user.append("- 期望时长：约 ").append(dto.getDuration()).append(" 秒\n");
        }
        if (dto.getRequirement() != null && !dto.getRequirement().isBlank()) {
            user.append("- 补充要求：").append(dto.getRequirement().trim()).append('\n');
        }
        LlmResponse resp;
        try {
            resp = llmClient.chat(LlmClient.connectionOf(model),
                    LlmRequest.of(prompts.render(PromptTemplates.CREATE)).text(user.toString()));
        } catch (LlmException e) {
            throw new BizException("生成失败：" + e.getMessage());
        }
        Creation c = new Creation();
        c.setSkillId(skill.getId());
        c.setTopic(dto.getTopic().trim());
        c.setRequirement(Objects.requireNonNullElse(dto.getRequirement(), ""));
        c.setContent(resp.text().strip());
        creationMapper.insert(c);
        return creationMapper.selectVOById(c.getId());
    }

    @Override
    public PageResult<CreationVO> page(CreationQuery query) {
        return PageResult.of(() -> creationMapper.count(query), () -> creationMapper.selectPage(query));
    }

    @Override
    public CreationVO detail(Long id) {
        return BizException.notNull(creationMapper.selectVOById(id), "创作记录不存在");
    }

    @Override
    public void delete(List<Long> ids) {
        creationMapper.deleteByIds(ids);
    }
}
