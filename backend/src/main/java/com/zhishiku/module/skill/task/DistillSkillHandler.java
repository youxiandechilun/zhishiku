package com.zhishiku.module.skill.task;

import com.zhishiku.common.constant.TaskType;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.creator.vo.CreatorVO;
import com.zhishiku.module.llm.service.LlmModelService;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import com.zhishiku.module.skill.entity.Skill;
import com.zhishiku.module.task.executor.TaskCanceledException;
import com.zhishiku.module.task.executor.TaskContext;
import com.zhishiku.module.task.executor.TaskHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 把用户勾选的视频提炼成一项技能
 */
@Component
@RequiredArgsConstructor
public class DistillSkillHandler implements TaskHandler {

    private final CreatorMapper creatorMapper;
    private final LlmModelService modelService;
    private final SkillDistiller distiller;

    @Override
    public String type() {
        return TaskType.DISTILL_SKILL;
    }

    @Override
    public void handle(TaskContext ctx) {
        CreatorVO creator = creatorMapper.selectVOById(ctx.getTask().getCreatorId());
        if (creator == null) {
            throw new TaskCanceledException();
        }
        ActiveModelVO model = modelService.requireActive();
        List<Long> videoIds = new ArrayList<>();
        ctx.payload().path("videoIds").forEach(n -> videoIds.add(n.asLong()));
        ctx.progress(10, "模型提炼中（" + model.label() + "）");
        Skill s = distiller.distill(ctx, model, creator, videoIds, ctx.payload().path("focus").asText(""));
        ctx.setResult(Map.of("skillId", s.getId(), "name", s.getName()));
    }
}
