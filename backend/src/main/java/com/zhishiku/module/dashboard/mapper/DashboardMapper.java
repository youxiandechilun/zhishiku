package com.zhishiku.module.dashboard.mapper;

import com.zhishiku.module.dashboard.vo.DashboardOverview.*;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

public interface DashboardMapper {
    Summary selectSummary(@Param("today") LocalDate today);
    List<TrendRow> selectTrend(@Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);
    List<Count> selectTaskStatuses();
    List<Count> selectAnalysisStatuses();
    List<Count> selectSkillScopes();
    List<TrackStat> selectTracks();
    List<RecentSkill> selectRecentSkills();
    List<RecentTask> selectRecentTasks();
}
