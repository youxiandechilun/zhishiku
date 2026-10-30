package com.zhishiku.common.config;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.DependsOn;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;
import java.util.Objects;

@Component
@DependsOn("textCapacityMigration")
@RequiredArgsConstructor
public class SpeechModelMigration implements InitializingBean {
    private final JdbcTemplate jdbc;
    private final Environment environment;
    @Override public void afterPropertiesSet() {
        if ("never".equalsIgnoreCase(environment.getProperty("spring.sql.init.mode"))) return;
        new ResourceDatabasePopulator(new ClassPathResource("db/migrations/20261022_speech_model.sql"))
                .execute(Objects.requireNonNull(jdbc.getDataSource()));
    }
}
