package com.zhishiku.module.skill.service;

import com.zhishiku.common.constant.Status;
import com.zhishiku.common.constant.TaskType;
import com.zhishiku.common.exception.BizException;
import com.zhishiku.module.creator.entity.Creator;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.llm.service.LlmModelService;
import com.zhishiku.module.setting.service.SettingService;
import com.zhishiku.module.skill.dto.ComposeSkillDTO;
import com.zhishiku.module.skill.mapper.SkillMapper;
import com.zhishiku.module.skill.vo.SkillVO;
import com.zhishiku.module.task.service.TaskService;
import com.zhishiku.module.track.mapper.TrackMapper;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.mapper.VideoAnalysisMapper;
import com.zhishiku.module.video.mapper.VideoMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
@RequiredArgsConstructor
public class SkillCompositionService {
    public static final List<String> DEFAULT_DIRECTIONS = List.of("选题策略与定位", "开头钩子与吸引力", "内容结构与叙事节奏",
            "口播表达与人设风格", "拍摄机位与画面设计", "剪辑节奏与字幕包装", "评论互动与涨粉引导", "转化方法与适用边界");
    private final SkillMapper skills;
    private final VideoMapper videos;
    private final VideoAnalysisMapper analyses;
    private final CreatorMapper creators;
    private final TrackMapper tracks;
    private final TaskService tasks;
    private final LlmModelService models;
    private final SettingService settings;

    public record Plan(List<Video> videos, List<SkillVO> skills, String targetName, List<String> directions) {}

    public Plan plan(ComposeSkillDTO dto) {
        BizException.isTrue(List.of("creator", "track", "fusion").contains(dto.getScope()), "蒸馏类型无效");
        String target = "自由融合";
        Creator owner = null;
        if ("creator".equals(dto.getScope())) {
            owner = BizException.notNull(creators.selectById(dto.getCreatorId()), "请选择博主");
            target = owner.getNickname();
        } else if ("track".equals(dto.getScope())) {
            target = BizException.notNull(tracks.selectById(dto.getTrackId()), "请选择归属赛道").getName();
        }
        List<Video> selected;
        if (owner != null && !"selected".equals(dto.getVideoScope())) {
            selected = videos.selectRecentByCreator(owner.getId(), dto.getCount(), "analyzed".equals(dto.getVideoScope()));
        } else {
            List<Long> ids = unique(dto.getVideoIds());
            selected = ids.isEmpty() ? List.of() : videos.selectByIds(ids);
            BizException.isTrue(selected.size() == ids.size(), "所选视频已被删除，请重新选择");
        }
        List<Long> skillIds = new ArrayList<>(unique(dto.getSkillIds()));
        if ("track".equals(dto.getScope()) && Boolean.TRUE.equals(dto.getIncludeTrackSkills())) {
            skillIds.addAll(skills.selectIdsByTrack(dto.getTrackId()));
        }
        skillIds = unique(skillIds);
        BizException.isTrue(selected.size() + skillIds.size() <= 200, "一次最多蒸馏 200 份材料，请缩小所选范围");
        List<SkillVO> selectedSkills = skillIds.stream().map(id -> BizException.notNull(skills.selectVOById(id), "来源 Skill 已被删除，请重新选择")).toList();
        for (Video v : selected) validateOwner(dto, v.getCreatorId(), null);
        for (SkillVO s : selectedSkills) validateOwner(dto, s.getCreatorId(), s.getTrackId());
        List<String> directions = dto.getDirections() == null ? List.of() : dto.getDirections().stream().filter(Objects::nonNull)
                .map(String::trim).filter(s -> !s.isBlank()).distinct().toList();
        return new Plan(List.copyOf(selected), selectedSkills, target, directions.isEmpty() ? DEFAULT_DIRECTIONS : directions);
    }

    private void validateOwner(ComposeSkillDTO dto, Long creatorId, Long trackId) {
        if ("creator".equals(dto.getScope())) {
            BizException.isTrue(Objects.equals(dto.getCreatorId(), creatorId), "博主 Skill 只能使用该博主的材料；跨博主请选自由融合或赛道 Skill");
        } else if ("track".equals(dto.getScope())) {
            Long actualTrack = trackId;
            if (creatorId != null && actualTrack == null) {
                Creator c = creators.selectById(creatorId);
                actualTrack = c == null ? null : c.getTrackId();
            }
            BizException.isTrue(Objects.equals(dto.getTrackId(), actualTrack), "赛道 Skill 只能使用同一赛道材料；跨赛道请选自由融合");
        }
    }

    public Map<String, Object> preview(ComposeSkillDTO dto) {
        Plan plan = plan(dto);
        Set<Long> available = plan.videos().isEmpty() ? Set.of() : new HashSet<>(analyses.selectByVideoIds(plan.videos().stream()
                .map(Video::getId).toList()).stream().map(a -> a.getVideoId()).toList());
        long ready = plan.videos().stream().filter(v -> available.contains(v.getId()) && Status.DONE.equals(v.getAnalysisStatus())).count();
        int durationLimit=settings.get().getMaxVideoSeconds();
        long longVideos = plan.videos().stream().filter(v -> v.getDuration() != null && v.getDuration() > durationLimit).count();
        List<Map<String, Object>> videoRows = plan.videos().stream().map(v -> {
            Map<String,Object> row = new LinkedHashMap<>();
            row.put("id",v.getId()); row.put("title",v.getTitle()); row.put("analysisStatus",v.getAnalysisStatus());
            row.put("duration",v.getDuration()); row.put("publishTime",v.getPublishTime()); row.put("imagePost",v.getImagePost());
            return row;
        }).toList();
        List<Map<String,Object>> skillRows = plan.skills().stream().map(s -> {
            Map<String,Object> row = new LinkedHashMap<>(); row.put("id",s.getId()); row.put("name",s.getName());
            row.put("scope",s.getScope()); row.put("creatorNickname",s.getCreatorNickname()); row.put("trackName",s.getTrackName());
            return row;
        }).toList();
        List<String> notes = new ArrayList<>();
        if ("creator".equals(dto.getScope()) && "latest".equals(dto.getVideoScope()) && Boolean.TRUE.equals(dto.getRefreshLatest()))
            notes.add("任务会先更新博主作品，以下为当前已拉取样本，最终按更新后的发布时间选择。");
        if ("creator".equals(dto.getScope()) && !"selected".equals(dto.getVideoScope()) && plan.videos().size() < dto.getCount())
            notes.add("当前可用视频不足 " + dto.getCount() + " 条，将按实际获取数量标明覆盖范围。");
        if (longVideos > 0) notes.add("含 " + longVideos + " 条超过常规分析时长的作品；包含长视频时会按完整时长处理，耗时可能增加。");
        if (ready < plan.videos().size()) notes.add("有 " + (plan.videos().size() - ready) + " 条需先分析，完成后会自动继续蒸馏。");
        return Map.of("videos", videoRows, "skills", skillRows, "videoCount", plan.videos().size(), "skillCount", plan.skills().size(),
                "analyzedCount", ready, "needsAnalysis", plan.videos().size()-ready, "longVideoCount",longVideos,
                "directions",plan.directions(),"notes",notes,"targetName",plan.targetName());
    }

    public Long submit(ComposeSkillDTO dto) {
        models.requireActive();
        Plan plan = plan(dto);
        boolean willFetch = "creator".equals(dto.getScope()) && "latest".equals(dto.getVideoScope()) && Boolean.TRUE.equals(dto.getRefreshLatest());
        BizException.isTrue(willFetch || !plan.videos().isEmpty() || !plan.skills().isEmpty(), "请至少选择一条视频或一份 Skill");
        dto.setDirections(plan.directions());
        dto.setSkillIds(plan.skills().stream().map(SkillVO::getId).toList());
        dto.setIncludeTrackSkills(false); // 提交时固定本轮输入，避免执行过程中范围漂移。
        Map<String,Object> payload = new LinkedHashMap<>(); payload.put("request",dto);
        if (!willFetch) payload.put("resolvedVideoIds",plan.videos().stream().map(Video::getId).toList());
        String label = switch (dto.getScope()) { case "creator" -> "博主"; case "track" -> "赛道"; default -> "融合"; };
        return tasks.submit(TaskType.COMPOSE_SKILL, "蒸馏"+label+" Skill「"+plan.targetName()+"」","creator".equals(dto.getScope())?dto.getCreatorId():null,null,payload);
    }

    public static List<Long> unique(List<Long> ids) {
        if (ids == null) return List.of();
        BizException.isTrue(ids.stream().allMatch(id -> id != null && id > 0), "材料编号无效");
        return ids.stream().distinct().toList();
    }
}
