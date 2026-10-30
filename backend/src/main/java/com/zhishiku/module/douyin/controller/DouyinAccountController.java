package com.zhishiku.module.douyin.controller;

import com.zhishiku.common.dto.IdsDTO;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.common.result.R;
import com.zhishiku.module.douyin.dto.AccountQuery;
import com.zhishiku.module.douyin.entity.DouyinAccount;
import com.zhishiku.module.douyin.service.DouyinAccountService;
import com.zhishiku.module.douyin.vo.LoginStatusVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 抖音账号
 */
@RestController
@RequestMapping("/api/accounts")
@RequiredArgsConstructor
public class DouyinAccountController {

    private final DouyinAccountService accountService;

    @GetMapping("/page")
    public R<PageResult<DouyinAccount>> page(AccountQuery query) {
        return R.ok(accountService.page(query));
    }

    @PutMapping("/enabled")
    public R<Void> setEnabled(@Valid @RequestBody IdsDTO dto, @RequestParam boolean enabled) {
        accountService.setEnabled(dto.getIds(), enabled);
        return R.ok();
    }

    @DeleteMapping
    public R<Void> delete(@Valid @RequestBody IdsDTO dto) {
        accountService.delete(dto.getIds());
        return R.ok();
    }

    @PostMapping("/{id}/check")
    public R<DouyinAccount> check(@PathVariable Long id) {
        return R.ok(accountService.check(id));
    }

    /** 开始扫码登录 */
    @PostMapping("/login")
    public R<LoginStatusVO> startLogin(@RequestParam(defaultValue = "false") boolean showWindow) {
        return R.ok(accountService.startLogin(showWindow));
    }

    @GetMapping("/login/{sessionId}")
    public R<LoginStatusVO> loginStatus(@PathVariable String sessionId) {
        return R.ok(accountService.loginStatus(sessionId));
    }

    @DeleteMapping("/login/{sessionId}")
    public R<Void> cancelLogin(@PathVariable String sessionId) {
        accountService.cancelLogin(sessionId);
        return R.ok();
    }
}
