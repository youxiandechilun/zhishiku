package com.zhishiku.module.task.controller;

import com.zhishiku.common.dto.IdsDTO;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.common.result.R;
import com.zhishiku.module.task.dto.TaskQuery;
import com.zhishiku.module.task.service.TaskService;
import com.zhishiku.module.task.vo.TaskVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 任务管理
 */
@RestController
@RequestMapping("/api/tasks")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    @GetMapping("/page")
    public R<PageResult<TaskVO>> page(TaskQuery query) {
        return R.ok(taskService.page(query));
    }

    @GetMapping("/stats")
    public R<Map<String, Long>> stats() {
        return R.ok(taskService.stats());
    }

    @GetMapping("/{id}")
    public R<TaskVO> detail(@PathVariable Long id) {
        return R.ok(taskService.detail(id));
    }

    @PostMapping("/retry")
    public R<Void> retry(@Valid @RequestBody IdsDTO dto) {
        taskService.retry(dto.getIds());
        return R.ok();
    }

    @PostMapping("/cancel")
    public R<Void> cancel(@Valid @RequestBody IdsDTO dto) {
        taskService.cancel(dto.getIds());
        return R.ok();
    }

    @DeleteMapping
    public R<Void> delete(@Valid @RequestBody IdsDTO dto) {
        taskService.delete(dto.getIds());
        return R.ok();
    }
}
