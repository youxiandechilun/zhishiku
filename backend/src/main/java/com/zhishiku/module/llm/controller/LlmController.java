package com.zhishiku.module.llm.controller;

import com.zhishiku.common.dto.IdsDTO;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.common.result.R;
import com.zhishiku.module.llm.dto.ModelDTO;
import com.zhishiku.module.llm.dto.ProviderDTO;
import com.zhishiku.module.llm.dto.ProviderQuery;
import com.zhishiku.module.llm.entity.LlmModel;
import com.zhishiku.module.llm.service.LlmModelService;
import com.zhishiku.module.llm.service.LlmProviderService;
import com.zhishiku.module.llm.vo.ActiveModelVO;
import com.zhishiku.module.llm.vo.ModelTestVO;
import com.zhishiku.module.llm.vo.ProviderVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 模型管理：供应商与模型
 */
@RestController
@RequestMapping("/api/llm")
@RequiredArgsConstructor
public class LlmController {

    private final LlmProviderService providerService;
    private final LlmModelService modelService;

    @GetMapping("/providers/page")
    public R<PageResult<ProviderVO>> page(ProviderQuery query) {
        return R.ok(providerService.page(query));
    }

    /** 新增供应商并自动拉取模型，返回新增的模型数 */
    @PostMapping("/providers")
    public R<Integer> add(@Valid @RequestBody ProviderDTO dto) {
        return R.ok(providerService.add(dto));
    }

    @PutMapping("/providers")
    public R<Void> update(@Valid @RequestBody ProviderDTO dto) {
        providerService.update(dto);
        return R.ok();
    }

    @DeleteMapping("/providers")
    public R<Void> delete(@Valid @RequestBody IdsDTO dto) {
        providerService.delete(dto.getIds());
        return R.ok();
    }

    @PostMapping("/providers/{id}/sync")
    public R<Integer> syncModels(@PathVariable Long id) {
        return R.ok(providerService.syncModels(id));
    }

    @GetMapping("/providers/{id}/models")
    public R<List<LlmModel>> models(@PathVariable Long id, @RequestParam(required = false) String keyword) {
        return R.ok(modelService.listByProvider(id, keyword));
    }

    @PutMapping("/models")
    public R<Void> updateModel(@Valid @RequestBody ModelDTO dto) {
        modelService.update(dto);
        return R.ok();
    }

    @DeleteMapping("/models")
    public R<Void> deleteModels(@Valid @RequestBody IdsDTO dto) {
        modelService.delete(dto.getIds());
        return R.ok();
    }

    @PostMapping("/models/{id}/activate")
    public R<Void> activate(@PathVariable Long id) {
        modelService.activate(id);
        return R.ok();
    }

    @PostMapping("/models/{id}/test")
    public R<ModelTestVO> test(@PathVariable Long id) {
        return R.ok(modelService.test(id));
    }

    @PostMapping("/models/{id}/activate-audio")
    public R<Void> activateAudio(@PathVariable Long id) { modelService.activateAudio(id); return R.ok(); }

    @DeleteMapping("/models/active-audio")
    public R<Void> deactivateAudio() { modelService.deactivateAudio(); return R.ok(); }

    @GetMapping("/models/active-audio")
    public R<ActiveModelVO> activeAudio() { return R.ok(modelService.getActiveAudioForDisplay()); }

    @PostMapping("/models/{id}/test-audio")
    public R<ModelTestVO> testAudio(@PathVariable Long id) {
        return R.ok(modelService.testAudio(id));
    }

    @GetMapping("/models/active")
    public R<ActiveModelVO> active() {
        return R.ok(modelService.getActiveForDisplay());
    }
}
