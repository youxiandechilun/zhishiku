package com.zhishiku.support;

import com.zhishiku.module.creation.entity.Creation;
import com.zhishiku.module.creator.entity.Creator;
import com.zhishiku.module.douyin.entity.DouyinAccount;
import com.zhishiku.module.llm.entity.LlmModel;
import com.zhishiku.module.llm.entity.LlmProvider;
import com.zhishiku.module.skill.entity.Skill;
import com.zhishiku.module.task.entity.Task;
import com.zhishiku.module.track.entity.Track;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.entity.VideoAnalysis;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.util.List;

/** 复制真实结构到同连接临时表，业务调度器无法看见测试写入，关闭连接即回收。 */
public final class MySqlFixture implements AutoCloseable {
    private final SqlSession session;
    public final JdbcTemplate jdbc;

    public MySqlFixture(String... tables) throws Exception {
        var source = new UnpooledDataSource("com.mysql.cj.jdbc.Driver", System.getenv("ZHISHIKU_MYSQL_TEST_URL"),
                System.getenv("ZHISHIKU_MYSQL_TEST_USER"), System.getenv("ZHISHIKU_MYSQL_TEST_PASSWORD"));
        var configuration = new Configuration(new Environment("text-capacity-test", new JdbcTransactionFactory(), source));
        configuration.setMapUnderscoreToCamelCase(true);
        for (Class<?> type : List.of(Creator.class, Video.class, VideoAnalysis.class, Skill.class, Creation.class,
                Track.class, Task.class, LlmModel.class, LlmProvider.class, DouyinAccount.class))
            configuration.getTypeAliasRegistry().registerAlias(type);
        for (String mapper : List.of("creator/CreatorMapper", "video/VideoMapper", "video/VideoAnalysisMapper",
                "skill/SkillMapper", "creation/CreationMapper", "track/TrackMapper", "task/TaskMapper",
                "llm/LlmModelMapper", "llm/LlmProviderMapper", "douyin/DouyinAccountMapper")) {
            String path = "mapper/" + mapper + ".xml";
            try (var xml = new ClassPathResource(path).getInputStream()) {
                new XMLMapperBuilder(xml, configuration, path, configuration.getSqlFragments()).parse();
            }
        }
        session = new SqlSessionFactoryBuilder().build(configuration).openSession(false);
        try {
            for (String table : tables) {
                if (!table.matches("[a-z_]+")) throw new IllegalArgumentException("Invalid test table");
                try (var statement = session.getConnection().createStatement()) {
                    String definition;
                    try (var rows = statement.executeQuery("SHOW CREATE TABLE `" + table + "`")) {
                        if (!rows.next()) throw new IllegalStateException("Missing test source table " + table);
                        definition = rows.getString(2).replaceFirst("^CREATE TABLE", "CREATE TEMPORARY TABLE");
                    }
                    statement.execute(definition);
                }
            }
            jdbc = new JdbcTemplate(new SingleConnectionDataSource(session.getConnection(), true));
        } catch (Exception e) {
            session.close();
            throw e;
        }
    }

    public <T> T mapper(Class<T> type) { return session.getMapper(type); }

    @Override
    public void close() {
        try { session.rollback(); } finally { session.close(); }
    }
}
