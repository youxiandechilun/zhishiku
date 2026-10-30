package com.zhishiku.module.dashboard.service;

import com.zhishiku.module.dashboard.mapper.DashboardMapper;
import com.zhishiku.module.dashboard.vo.DashboardOverview.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DashboardServiceTest {
    private DashboardMapper mapper;
    private DashboardService service;
    private final LocalDateTime now = LocalDateTime.of(2026, 10, 21, 12, 30);

    @BeforeEach
    void setUp() {
        mapper = mock(DashboardMapper.class);
        service = new DashboardService(mapper);
        when(mapper.selectSummary(any())).thenReturn(new Summary());
    }

    @Test
    void fillsMissingDaysWithZeroAndKeepsActualProductionCounts() {
        TrendRow first = new TrendRow();
        first.setStatDate(LocalDate.of(2026, 9, 22)); first.setReports(3);
        TrendRow last = new TrendRow();
        last.setStatDate(now.toLocalDate()); last.setSkills(4); last.setCreations(2);
        when(mapper.selectTrend(any(), any())).thenReturn(List.of(last, first));

        var result = service.buildOverview(now);
        assertThat(result.trend()).hasSize(30);
        assertThat(result.trend().getFirst().date()).isEqualTo(first.getStatDate());
        assertThat(result.trend().getFirst().reports()).isEqualTo(3);
        assertThat(result.trend().get(1).reports()).isZero();
        assertThat(result.trend().getLast().skills()).isEqualTo(4);
        assertThat(result.trend().getLast().creations()).isEqualTo(2);
        verify(mapper).selectTrend(LocalDate.of(2026, 9, 22), LocalDate.of(2026, 10, 22));
        verify(mapper).selectSummary(now.toLocalDate());
    }

    @Test
    void emptyDatabaseReturnsStableZeroCountsAndThirtyDates() {
        var result = service.buildOverview(now);
        assertThat(result.trend()).hasSize(30).allMatch(day -> day.reports() == 0 && day.skills() == 0 && day.creations() == 0);
        assertThat(result.taskStatuses()).extracting(Count::getKey).containsExactly("running", "pending", "success", "failed", "canceled");
        assertThat(result.taskStatuses()).allMatch(row -> row.getCount() == 0);
        assertThat(result.skillScopes()).hasSize(4);
        assertThat(result.tracks()).isEmpty();
        assertThat(result.recentSkills()).isEmpty();
    }

    @Test
    void preservesUnexpectedStatusesAndDoesNotExposeProviderSecrets() {
        when(mapper.selectTaskStatuses()).thenReturn(List.of(new Count("success", 9), new Count("paused", 2)));
        var result = service.buildOverview(now);
        assertThat(result.taskStatuses()).extracting(Count::getCount).containsExactly(0L, 0L, 9L, 0L, 0L, 2L);
        assertThat(Summary.class.getDeclaredFields()).extracting(java.lang.reflect.Field::getName)
                .doesNotContain("apiKey", "baseUrl", "stateFile");
    }
}
