package com.zhishiku.module.skill.dto;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.util.ArrayList;
import java.util.List;

/** 视频、已有 Skill 均可作为蒸馏材料，产物可继续参与下一轮蒸馏。 */
@Data
public class ComposeSkillDTO {
    @Pattern(regexp = "creator|track|fusion", message = "请选择博主、赛道或自由融合")
    @NotBlank
    private String scope = "creator";
    private Long creatorId;
    private Long trackId;
    @Pattern(regexp = "latest|selected|analyzed")
    @NotBlank
    private String videoScope = "latest";
    @NotNull @Min(1) @Max(200)
    private Integer count = 30;
    private Boolean refreshLatest = true;
    private Boolean autoAnalyze = true;
    private Boolean allowPartial = false;
    private Boolean allowLongVideos = true;
    private Boolean includeTrackSkills = false;
    @Size(max = 200)
    private List<@Positive Long> videoIds = new ArrayList<>();
    @Size(max = 200)
    private List<@Positive Long> skillIds = new ArrayList<>();
    @Size(max = 30)
    private List<@NotBlank @Size(max = 100) String> directions = new ArrayList<>();
    @Size(max = 128)
    private String name = "";
    @Size(max = 4000)
    private String requirement = "";
}
