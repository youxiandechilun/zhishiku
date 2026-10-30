package com.zhishiku.module.knowledge.controller;

import com.zhishiku.common.result.R;
import com.zhishiku.module.knowledge.service.KnowledgeVaultService;
import com.zhishiku.module.knowledge.service.KnowledgeWorkspaceService;
import com.zhishiku.module.knowledge.dto.*;
import com.zhishiku.module.knowledge.vo.KnowledgeMutation;
import jakarta.validation.Valid;
import com.zhishiku.module.knowledge.vo.KnowledgeDetail;
import com.zhishiku.module.knowledge.vo.KnowledgeSnapshot;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/knowledge")
@RequiredArgsConstructor
public class KnowledgeController {
    private final KnowledgeVaultService vault;
    private final KnowledgeWorkspaceService workspace;

    @GetMapping public R<KnowledgeSnapshot> snapshot() { return R.ok(vault.snapshot()); }
    @GetMapping("/search") public R<java.util.List<com.zhishiku.module.knowledge.vo.KnowledgeSearchResult>> search(@RequestParam(defaultValue = "") String q) {
        if (q.length() > 500) throw new com.zhishiku.common.exception.BizException("搜索内容最多 500 个字");
        return R.ok(vault.search(q));
    }
    @PostMapping("/sync") public R<KnowledgeSnapshot> sync() { return R.ok(vault.refresh()); }
    @PostMapping("/documents") public R<KnowledgeMutation> createDocument(@Valid @RequestBody KnowledgeCreateDTO request) { return R.ok(workspace.create(request, false)); }
    @PostMapping("/folders") public R<KnowledgeMutation> createFolder(@Valid @RequestBody KnowledgeCreateDTO request) { return R.ok(workspace.create(request, true)); }
    @GetMapping("/trash") public R<java.util.List<com.zhishiku.module.knowledge.vo.KnowledgeTrashItem>> trashItems() { return R.ok(workspace.trashItems()); }
    @PostMapping("/entries/{key}/trash") public R<KnowledgeMutation> trash(@PathVariable String key, @Valid @RequestBody KnowledgeRevisionDTO request) { return R.ok(workspace.trash(key, request)); }
    @PostMapping("/entries/{key}/restore") public R<KnowledgeMutation> restore(@PathVariable String key, @Valid @RequestBody KnowledgeRevisionDTO request) { return R.ok(workspace.restore(key, request)); }
    @PutMapping("/entries/{key}/name") public R<KnowledgeMutation> rename(@PathVariable String key, @Valid @RequestBody KnowledgeRenameDTO request) { return R.ok(workspace.rename(key, request)); }
    @PutMapping("/entries/{key}/parent") public R<KnowledgeMutation> move(@PathVariable String key, @Valid @RequestBody KnowledgeMoveDTO request) { return R.ok(workspace.move(key, request)); }
    @PutMapping("/documents/{key}") public R<KnowledgeMutation> update(@PathVariable String key, @Valid @RequestBody KnowledgeEditDTO request) { return R.ok(workspace.update(key, request)); }
    @GetMapping("/documents/{key}") public R<KnowledgeDetail> document(@PathVariable String key) { return R.ok(vault.document(key)); }
    @GetMapping("/documents/{key}/export") public ResponseEntity<byte[]> export(@PathVariable String key) {
        KnowledgeDetail detail = vault.document(key);
        String path = detail.document().path();
        return attachment(path.substring(path.lastIndexOf('/') + 1), "text/markdown", detail.markdown().getBytes(StandardCharsets.UTF_8));
    }
    @GetMapping("/export") public ResponseEntity<byte[]> exportVault() { return attachment("知识库.zip", "application/zip", vault.exportZip()); }
    private static ResponseEntity<byte[]> attachment(String name, String mime, byte[] bytes) {
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name, StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(mime)).body(bytes);
    }
}
