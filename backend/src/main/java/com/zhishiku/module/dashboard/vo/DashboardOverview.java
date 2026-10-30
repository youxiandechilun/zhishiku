package com.zhishiku.module.dashboard.vo;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record DashboardOverview(Summary summary, List<TrendDay> trend, List<Count> taskStatuses,
                                List<Count> analysisStatuses, List<Count> skillScopes,
                                List<TrackStat> tracks, List<RecentSkill> recentSkills,
                                List<RecentTask> recentTasks, String updatedAt) {

    @Data
    public static class Summary {
        private long creators;
        private long videos;
        private long reports;
        private long skills;
        private long creations;
        private long tracks;
        private long todayCreators;
        private long todayVideos;
        private long todayReports;
        private long todaySkills;
        private long todayCreations;
        private long availableAccounts;
        private String activeModel;
    }

    @Data
    public static class Count {
        private String key;
        private long count;

        public Count() { }
        public Count(String key, long count) { this.key = key; this.count = count; }
    }

    @Data
    public static class TrendRow {
        private LocalDate statDate;
        private long reports;
        private long skills;
        private long creations;
    }

    public record TrendDay(LocalDate date, long reports, long skills, long creations) { }

    @Data
    public static class TrackStat {
        private Long id;
        private String name;
        private long creators;
        private long videos;
        private long skills;
    }

    @Data
    public static class RecentSkill {
        private Long id;
        private String name;
        private String scope;
        private String creatorNickname;
        private String trackName;
        private LocalDateTime updateTime;
    }

    @Data
    public static class RecentTask {
        private Long id;
        private String type;
        private String title;
        private String status;
        private int progress;
        private LocalDateTime createTime;
    }
}
