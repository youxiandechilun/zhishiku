package com.zhishiku.module.douyin.controller;

import com.zhishiku.common.dto.IdsDTO;
import com.zhishiku.common.result.PageResult;
import com.zhishiku.common.result.R;
import com.zhishiku.module.douyin.dto.AccountQuery;
import com.zhishiku.module.douyin.dto.LoginInputDTO;
import com.zhishiku.module.douyin.entity.DouyinAccount;
import com.zhishiku.module.douyin.service.DouyinAccountService;
import com.zhishiku.module.douyin.vo.LoginStatusVO;
import com.zhishiku.module.douyin.vo.LoginFrameVO;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletResponse;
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
    public R<LoginStatusVO> startLogin(HttpSession session, HttpServletResponse response) {
        noStore(response);
        return R.ok(accountService.startLogin(session.getId()));
    }

    @GetMapping("/login/{sessionId}")
    public R<LoginStatusVO> loginStatus(@PathVariable String sessionId, HttpSession session, HttpServletResponse response) {
        noStore(response);
        return R.ok(accountService.loginStatus(session.getId(), sessionId));
    }

    @GetMapping("/login/{sessionId}/frame")
    public R<LoginFrameVO> loginFrame(@PathVariable String sessionId, HttpSession session, HttpServletResponse response) {
        noStore(response);
        return R.ok(accountService.loginFrame(session.getId(), sessionId));
    }

    @PostMapping("/login/{sessionId}/input")
    public R<Void> loginInput(@PathVariable String sessionId, HttpSession session,
                              @Valid @RequestBody LoginInputDTO input, HttpServletResponse response) {
        noStore(response);
        accountService.loginInput(session.getId(), sessionId, input);
        return R.ok();
    }

    @DeleteMapping("/login/{sessionId}")
    public R<Void> cancelLogin(@PathVariable String sessionId, HttpSession session, HttpServletResponse response) {
        noStore(response);
        accountService.cancelLogin(session.getId(), sessionId);
        return R.ok();
    }

    private static void noStore(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store, private");
        response.setHeader("Pragma", "no-cache");
    }
}
