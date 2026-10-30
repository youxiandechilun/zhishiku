package com.zhishiku.module.dashboard.controller;

import com.zhishiku.common.result.R;
import com.zhishiku.module.dashboard.service.DashboardService;
import com.zhishiku.module.dashboard.vo.DashboardOverview;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {
    private final DashboardService service;

    @GetMapping("/overview")
    public R<DashboardOverview> overview() {
        return R.ok(service.overview());
    }
}
