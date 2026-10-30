package com.zhishiku.module.track.controller;

import com.zhishiku.common.dto.IdsDTO;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.common.result.R;
import com.zhishiku.module.track.dto.TrackDTO;
import com.zhishiku.module.track.dto.TrackQuery;
import com.zhishiku.module.track.service.TrackService;
import com.zhishiku.module.track.vo.TrackVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 赛道管理
 */
@RestController
@RequestMapping("/api/tracks")
@RequiredArgsConstructor
public class TrackController {

    private final TrackService trackService;

    @GetMapping("/page")
    public R<PageResult<TrackVO>> page(TrackQuery query) {
        return R.ok(trackService.page(query));
    }

    /** 下拉选项 */
    @GetMapping("/all")
    public R<List<TrackVO>> all() {
        return R.ok(trackService.listAll());
    }

    @PostMapping
    public R<Void> add(@Valid @RequestBody TrackDTO dto) {
        trackService.add(dto);
        return R.ok();
    }

    @PutMapping
    public R<Void> update(@Valid @RequestBody TrackDTO dto) {
        trackService.update(dto);
        return R.ok();
    }

    @DeleteMapping
    public R<Void> delete(@Valid @RequestBody IdsDTO dto) {
        trackService.delete(dto.getIds());
        return R.ok();
    }
}
