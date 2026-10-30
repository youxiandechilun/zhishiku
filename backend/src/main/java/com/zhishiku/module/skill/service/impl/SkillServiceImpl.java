package com.zhishiku.module.skill.service.impl;

import com.zhishiku.common.constant.Status;
import com.zhishiku.common.constant.TaskType;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.common.util.TitleUtils;
import com.zhishiku.module.creation.mapper.CreationMapper;
import com.zhishiku.module.creator.entity.Creator;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.llm.service.LlmModelService;
import com.zhishiku.module.skill.dto.DistillDTO;
import com.zhishiku.module.skill.dto.SkillEditDTO;
import com.zhishiku.module.skill.dto.SkillQuery;
import com.zhishiku.module.skill.entity.Skill;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.skill.service.SkillService;
import com.zhishiku.module.skill.vo.SkillDetailVO;
import com.zhishiku.module.skill.vo.SkillTreeNode;
import com.zhishiku.module.skill.vo.SkillVO;
import com.zhishiku.module.task.service.TaskService;
import com.zhishiku.module.track.mapper.TrackMapper;
import com.zhishiku.module.track.vo.TrackVO;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.mapper.VideoMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class SkillServiceImpl implements SkillService {

    private final SkillMapper skillMapper;
    private final CreationMapper creationMapper;
    private final CreatorMapper creatorMapper;
    private final TrackMapper trackMapper;
    private final VideoMapper videoMapper;
    private final TaskService taskService;
    private final LlmModelService modelService;
    private final com.zhishiku.module.knowledge.service.KnowledgeVaultService knowledgeVault;

    @Override
    public PageResult<SkillVO> page(SkillQuery query) {
        return PageResult.of(() -> skillMapper.count(query), () -> skillMapper.selectPage(query));
    }

    @Override
    public List<SkillTreeNode> tree() {
        Map<Long, SkillTreeNode> trackNodes = new LinkedHashMap<>();
        for (TrackVO t : trackMapper.selectAll()) {
            SkillTreeNode n = new SkillTreeNode();
            n.setType("track");
            n.setId(t.getId());
            n.setLabel(t.getName());
            n.setColor(t.getColor());
            n.setSkillCount(0);
            trackNodes.put(t.getId(), n);
        }
        SkillTreeNode uncategorized = new SkillTreeNode();
        uncategorized.setType("track");
        uncategorized.setId(-1L);
        uncategorized.setLabel("未分类");
        uncategorized.setColor("#909399");
        uncategorized.setSkillCount(0);
        for (SkillTreeNode c : skillMapper.selectCreatorNodes()) {
            SkillTreeNode parent = c.getTrackId() == null ? uncategorized
                    : trackNodes.getOrDefault(c.getTrackId(), uncategorized);
            parent.getChildren().add(c);
            parent.setSkillCount(parent.getSkillCount() + c.getSkillCount());
        }
        SkillTreeNode fusion = new SkillTreeNode(); fusion.setId(-2L); fusion.setType("scope"); fusion.setScope("fusion");
        fusion.setLabel("自由融合"); fusion.setColor("#9b59b6"); fusion.setSkillCount(0);
        for (SkillTreeNode s : skillMapper.selectUnownedNodes()) {
            SkillTreeNode parent = "fusion".equals(s.getScope()) ? fusion
                    : s.getTrackId() == null ? uncategorized : trackNodes.getOrDefault(s.getTrackId(),uncategorized);
            parent.getChildren().add(s); parent.setSkillCount(parent.getSkillCount()+1);
        }
        List<SkillTreeNode> roots = new ArrayList<>(trackNodes.values());
        if (!uncategorized.getChildren().isEmpty()) {
            roots.add(uncategorized);
        }
        if (!fusion.getChildren().isEmpty()) roots.add(fusion);
        return roots;
    }

    @Override
    public SkillDetailVO detail(Long id) {
        SkillDetailVO vo = new SkillDetailVO();
        vo.setSkill(BizException.notNull(skillMapper.selectVOById(id), "技能不存在"));
        vo.setVideos(skillMapper.selectVideosBySkillId(id));
        vo.setSourceSkills(skillMapper.selectSourceSkills(id));
        return vo;
    }

    @Override
    public void update(SkillEditDTO dto) {
        BizException.notNull(skillMapper.selectById(dto.getId()), "技能不存在");
        Skill s = new Skill();
        s.setId(dto.getId());
        s.setName(dto.getName().trim());
        s.setDescription(Objects.requireNonNullElse(dto.getDescription(), ""));
        s.setTags(JsonUtils.toJson(dto.getTags() == null ? List.of() : dto.getTags()));
        s.setContent(dto.getContent());
        skillMapper.update(s);
        knowledgeVault.requestSync();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(List<Long> ids) {
        creationMapper.deleteBySkillIds(ids);
        skillMapper.deleteSkillVideosBySkillIds(ids);
        skillMapper.deleteSourcesBySkillIds(ids);
        skillMapper.deleteByIds(ids);
        knowledgeVault.requestSync();
    }

    @Override
    public String exportMarkdown(Long id) {
        SkillVO s = BizException.notNull(skillMapper.selectVOById(id), "技能不存在");
        List<Video> videos = skillMapper.selectVideosBySkillId(id);
        StringBuilder sb = new StringBuilder();
        sb.append("---\n")
                .append("name: ").append(yaml(s.getName())).append('\n')
                .append("description: ").append(yaml(s.getDescription())).append('\n')
                .append("---\n\n")
                .append(Objects.requireNonNullElse(s.getContent(), "").strip()).append("\n\n")
                .append("---\n\n## 来源\n\n")
                .append("- Skill 层级：").append(Objects.requireNonNullElse(s.getScope(),"focused"))
                .append("\n- 归属：").append(Objects.requireNonNullElse(s.getCreatorNickname(),Objects.requireNonNullElse(s.getTrackName(),"自由融合")));
        if (s.getTrackName() != null) {
            sb.append("（").append(s.getTrackName()).append("）");
        }
        sb.append('\n');
        if (s.getDirections()!=null) sb.append("- 蒸馏方向：").append(String.join("、",JsonUtils.toStringList(s.getDirections()))).append('\n');
        for (var source : skillMapper.selectSourceSkills(id)) sb.append("- 来源 Skill：").append(source.getName())
                .append("（S").append(source.getId()).append("，").append(source.getScope()).append("）")
                .append(Boolean.TRUE.equals(source.getAvailable())?"":"［上游已删除，保留蒸馏时快照］").append('\n');
        for (Video v : videos) {
            sb.append("- [").append(TitleUtils.shortTitle(v.getTitle())).append("](https://www.douyin.com/")
                    .append(Boolean.TRUE.equals(v.getImagePost())?"note/":"video/")
                    .append(v.getAwemeId()).append(")\n");
        }
        return sb.toString();
    }

    @Override
    public Long distill(DistillDTO dto) {
        modelService.requireActive();
        Creator c = BizException.notNull(creatorMapper.selectById(dto.getCreatorId()), "博主不存在");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("focus", Objects.requireNonNullElse(dto.getFocus(), ""));
        if (dto.getVideoIds() == null || dto.getVideoIds().isEmpty()) {
            BizException.isTrue(!videoMapper.selectIdsByCreator(c.getId(), List.of(Status.DONE)).isEmpty(),
                    "该博主还没有分析完成的视频，请先分析视频");
            return taskService.submit(TaskType.DISTILL_AUTO, "按主题自动提炼「" + c.getNickname() + "」的技能",
                    c.getId(), null, payload);
        }
        List<Video> videos = videoMapper.selectByIds(dto.getVideoIds());
        long notDone = videos.stream().filter(v -> !Status.DONE.equals(v.getAnalysisStatus())).count();
        BizException.isTrue(notDone == 0, "所选视频中有 " + notDone + " 条还没分析完成，请先分析或取消勾选");
        payload.put("videoIds", dto.getVideoIds());
        return taskService.submit(TaskType.DISTILL_SKILL,
                "从 " + videos.size() + " 条视频提炼「" + c.getNickname() + "」的技能", c.getId(), null, payload);
    }

    private static String yaml(String s) {
        String v = s == null ? "" : s.replace("\n", " ").replace("\"", "'");
        return "\"" + v + "\"";
    }
}
