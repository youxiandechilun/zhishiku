package com.zhishiku.module.video.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;

import java.util.Objects;

/** 在任务调度和 HTTP 入库开始前，升级已有数据库的作品文案字段。 */
@Component
@RequiredArgsConstructor
public class VideoSchemaMigration implements InitializingBean {
    private final JdbcTemplate jdbc;
    private final Environment environment;

    @Override
    public void afterPropertiesSet() {
        if ("never".equalsIgnoreCase(environment.getProperty("spring.sql.init.mode"))) return;
        new ResourceDatabasePopulator(new ClassPathResource("db/migrations/20261022_video_title.sql"))
                .execute(Objects.requireNonNull(jdbc.getDataSource()));
    }
}
