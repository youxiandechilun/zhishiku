package com.zhishiku.module.creator.controller;

import com.zhishiku.common.dto.IdsDTO;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.common.result.R;
import com.zhishiku.module.creator.dto.CreatorAddDTO;
import com.zhishiku.module.creator.dto.CreatorEditDTO;
import com.zhishiku.module.creator.dto.CreatorQuery;
import com.zhishiku.module.creator.service.CreatorService;
import com.zhishiku.module.creator.vo.CreatorVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 我的博主
 */
@RestController
@RequestMapping("/api/creators")
@RequiredArgsConstructor
public class CreatorController {

    private final CreatorService creatorService;

    @GetMapping("/page")
    public R<PageResult<CreatorVO>> page(CreatorQuery query) {
        return R.ok(creatorService.page(query));
    }

    @GetMapping("/{id}")
    public R<CreatorVO> detail(@PathVariable Long id) {
        return R.ok(creatorService.detail(id));
    }

    @PostMapping
    public R<Long> add(@Valid @RequestBody CreatorAddDTO dto) {
        return R.ok(creatorService.add(dto));
    }

    @PutMapping
    public R<Void> update(@Valid @RequestBody CreatorEditDTO dto) {
        creatorService.update(dto);
        return R.ok();
    }

    @DeleteMapping
    public R<Void> delete(@Valid @RequestBody IdsDTO dto) {
        creatorService.delete(dto.getIds());
        return R.ok();
    }

    /** 重新拉取资料与作品 */
    @PostMapping("/refresh")
    public R<Void> refresh(@Valid @RequestBody IdsDTO dto, @RequestParam(required = false) Integer fetchCount,
                          @RequestParam(required = false) Integer popularCount) {
        creatorService.refresh(dto.getIds(), fetchCount, popularCount);
        return R.ok();
    }
}
