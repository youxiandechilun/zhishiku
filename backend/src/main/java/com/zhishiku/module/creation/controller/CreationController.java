package com.zhishiku.module.creation.controller;

import com.zhishiku.common.dto.IdsDTO;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.common.result.R;
import com.zhishiku.module.creation.dto.CreationQuery;
import com.zhishiku.module.creation.service.CreationService;
import com.zhishiku.module.creation.vo.CreationVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 创作记录
 */
@RestController
@RequestMapping("/api/creations")
@RequiredArgsConstructor
public class CreationController {

    private final CreationService creationService;

    @GetMapping("/page")
    public R<PageResult<CreationVO>> page(CreationQuery query) {
        return R.ok(creationService.page(query));
    }

    @GetMapping("/{id}")
    public R<CreationVO> detail(@PathVariable Long id) {
        return R.ok(creationService.detail(id));
    }

    @DeleteMapping
    public R<Void> delete(@Valid @RequestBody IdsDTO dto) {
        creationService.delete(dto.getIds());
        return R.ok();
    }
}
