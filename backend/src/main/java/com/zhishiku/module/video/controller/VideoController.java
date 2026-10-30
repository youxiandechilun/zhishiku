package com.zhishiku.module.video.controller;

import com.zhishiku.common.dto.IdsDTO;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.common.result.R;
import com.zhishiku.module.video.dto.AnalyzeDTO;
import com.zhishiku.module.video.dto.VideoQuery;
import com.zhishiku.module.video.dto.VideoImportDTO;
import com.zhishiku.module.video.service.VideoPlaybackService;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import com.zhishiku.module.video.service.VideoService;
import com.zhishiku.module.video.vo.VideoDetailVO;
import com.zhishiku.module.video.vo.VideoVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 视频与分析报告
 */
@RestController
@RequestMapping("/api/videos")
@RequiredArgsConstructor
public class VideoController {

    private final VideoService videoService;
    private final VideoPlaybackService playbackService;

    @PostMapping("/import")
    public R<Long> importWork(@Valid @RequestBody VideoImportDTO dto) {
        return R.ok(playbackService.importWork(dto));
    }

    @GetMapping("/{id}/playback")
    public R<java.util.Map<String, Object>> playback(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean refresh) {
        return R.ok(playbackService.playback(id, refresh));
    }

    @GetMapping("/{id}/media")
    public void media(@PathVariable Long id, @RequestParam(defaultValue = "video") String kind,
                      @RequestParam(defaultValue = "0") int index,
                      @RequestHeader(value = "Range", required = false) String range,
                      HttpServletResponse response) throws IOException {
        try {
            playbackService.stream(id, kind, index, range, response);
        } catch (com.zhishiku.common.exception.BizException e) {
            if (!response.isCommitted()) response.sendError(502, e.getMessage());
        }
    }

    @GetMapping("/page")
    public R<PageResult<VideoVO>> page(VideoQuery query) {
        return R.ok(videoService.page(query));
    }

    @GetMapping("/{id}")
    public R<VideoDetailVO> detail(@PathVariable Long id) {
        return R.ok(videoService.detail(id));
    }

    @DeleteMapping
    public R<Void> delete(@Valid @RequestBody IdsDTO dto) {
        videoService.delete(dto.getIds());
        return R.ok();
    }

    /** 提交分析，返回排队数量 */
    @PostMapping("/analyze")
    public R<Integer> analyze(@Valid @RequestBody AnalyzeDTO dto) {
        return R.ok(videoService.analyze(dto));
    }
}
