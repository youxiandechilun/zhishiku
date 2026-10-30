package com.zhishiku.module.skill.controller;

import com.zhishiku.common.dto.IdsDTO;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.common.result.R;
import com.zhishiku.module.creation.dto.CreateDTO;
import com.zhishiku.module.creation.service.CreationService;
import com.zhishiku.module.creation.vo.CreationVO;
import com.zhishiku.module.skill.dto.DistillDTO;
import com.zhishiku.module.skill.dto.ComposeSkillDTO;
import com.zhishiku.module.skill.service.SkillCompositionService;
import com.zhishiku.module.skill.dto.SkillEditDTO;
import com.zhishiku.module.skill.dto.SkillQuery;
import com.zhishiku.module.skill.service.SkillService;
import com.zhishiku.module.skill.vo.SkillDetailVO;
import com.zhishiku.module.skill.vo.SkillTreeNode;
import com.zhishiku.module.skill.vo.SkillVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 知识库（技能）
 */
@RestController
@RequestMapping("/api/skills")
@RequiredArgsConstructor
public class SkillController {

    private final SkillService skillService;
    private final CreationService creationService;
    private final SkillCompositionService compositionService;

    @PostMapping("/compose/preview")
    public R<java.util.Map<String, Object>> preview(@Valid @RequestBody ComposeSkillDTO dto) {
        return R.ok(compositionService.preview(dto));
    }

    @PostMapping("/compose")
    public R<Long> compose(@Valid @RequestBody ComposeSkillDTO dto) {
        return R.ok(compositionService.submit(dto));
    }

    @GetMapping("/page")
    public R<PageResult<SkillVO>> page(SkillQuery query) {
        return R.ok(skillService.page(query));
    }

    @GetMapping("/tree")
    public R<List<SkillTreeNode>> tree() {
        return R.ok(skillService.tree());
    }

    @GetMapping("/{id}")
    public R<SkillDetailVO> detail(@PathVariable Long id) {
        return R.ok(skillService.detail(id));
    }

    @PutMapping
    public R<Void> update(@Valid @RequestBody SkillEditDTO dto) {
        skillService.update(dto);
        return R.ok();
    }

    @DeleteMapping
    public R<Void> delete(@Valid @RequestBody IdsDTO dto) {
        skillService.delete(dto.getIds());
        return R.ok();
    }

    /** 下载 SKILL.md */
    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> export(@PathVariable Long id) {
        SkillDetailVO detail = skillService.detail(id);
        String fileName = detail.getSkill().getName().replaceAll("[\\\\/:*?\"<>|]", "_") + ".md";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(fileName, StandardCharsets.UTF_8).build().toString())
                .contentType(new MediaType("text", "markdown", StandardCharsets.UTF_8))
                .body(skillService.exportMarkdown(id).getBytes(StandardCharsets.UTF_8));
    }

    /** 提交提炼任务，返回任务 ID */
    @PostMapping("/distill")
    public R<Long> distill(@Valid @RequestBody DistillDTO dto) {
        return R.ok(skillService.distill(dto));
    }

    /** 用技能生成文案与拍摄方案 */
    @PostMapping("/create")
    public R<CreationVO> create(@Valid @RequestBody CreateDTO dto) {
        return R.ok(creationService.create(dto));
    }
}
