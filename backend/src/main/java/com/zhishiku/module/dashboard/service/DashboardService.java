package com.zhishiku.module.dashboard.service;

import com.zhishiku.module.dashboard.mapper.DashboardMapper;
import com.zhishiku.module.dashboard.vo.DashboardOverview;
import com.zhishiku.module.dashboard.vo.DashboardOverview.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DashboardService {
    private final DashboardMapper mapper;

    @Transactional(readOnly = true)
    public DashboardOverview overview() {
        return buildOverview(LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
    }

    DashboardOverview buildOverview(LocalDateTime now) {
        var today = now.toLocalDate();
        var start = today.minusDays(29);
        var rows = mapper.selectTrend(start, today.plusDays(1)).stream()
                .collect(Collectors.toMap(TrendRow::getStatDate, Function.identity()));
        var trend = start.datesUntil(today.plusDays(1)).map(date -> {
            var row = rows.get(date);
            return new TrendDay(date, row == null ? 0 : row.getReports(),
                    row == null ? 0 : row.getSkills(), row == null ? 0 : row.getCreations());
        }).toList();
        return new DashboardOverview(mapper.selectSummary(today), trend,
                counts(mapper.selectTaskStatuses(), List.of("running", "pending", "success", "failed", "canceled")),
                counts(mapper.selectAnalysisStatuses(), List.of("done", "running", "queued", "none", "failed")),
                counts(mapper.selectSkillScopes(), List.of("focused", "creator", "track", "fusion")),
                mapper.selectTracks(), mapper.selectRecentSkills(), mapper.selectRecentTasks(),
                now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
    }

    private List<Count> counts(List<Count> rows, List<String> order) {
        Map<String, Long> values = new LinkedHashMap<>();
        order.forEach(key -> values.put(key, 0L));
        rows.forEach(row -> values.merge(row.getKey() == null ? "other" : row.getKey(), row.getCount(), Long::sum));
        var result = new ArrayList<Count>();
        values.forEach((key, value) -> result.add(new Count(key, value)));
        return result;
    }
}
