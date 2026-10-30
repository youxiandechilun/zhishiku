package com.zhishiku.module.video.service;

import com.zhishiku.common.config.AppProperties;
import com.zhishiku.common.media.MediaStore;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.douyin.client.DouyinHttp;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.mapper.VideoMapper;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** 真实 MySQL 回归；同连接临时表隔离，关闭会话即消失，不写入业务记录。 */
@EnabledIfEnvironmentVariable(named = "ZHISHIKU_MYSQL_TEST_URL", matches = ".+")
class VideoIngestPersistenceTest {
    @TempDir Path dataDir;

    @Test
    void preservesFullCaptionOnInsertAndDuplicateUpdateIncludingEmojiAndEmptyText() throws Exception {
        var source = new UnpooledDataSource("com.mysql.cj.jdbc.Driver",
                System.getenv("ZHISHIKU_MYSQL_TEST_URL"), System.getenv("ZHISHIKU_MYSQL_TEST_USER"),
                System.getenv("ZHISHIKU_MYSQL_TEST_PASSWORD"));
        var configuration = new Configuration(new Environment("caption-test", new JdbcTransactionFactory(), source));
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.getTypeAliasRegistry().registerAlias("Video", Video.class);
        String mapperPath = "mapper/video/VideoMapper.xml";
        try (var xml = new ClassPathResource(mapperPath).getInputStream()) {
            new XMLMapperBuilder(xml, configuration, mapperPath, configuration.getSqlFragments()).parse();
        }

        try (var session = new SqlSessionFactoryBuilder().build(configuration).openSession(false)) {
            try (var statement = session.getConnection().createStatement()) {
                String definition;
                try (var rows = statement.executeQuery("SHOW CREATE TABLE video")) {
                    assertThat(rows.next()).isTrue();
                    definition = rows.getString(2).replaceFirst("^CREATE TABLE", "CREATE TEMPORARY TABLE");
                }
                // MySQL 不允许 CREATE ... video LIKE video；直接使用现有表定义建立临时影子表。
                statement.execute(definition);
            }
            AppProperties props = new AppProperties();
            props.setDataDir(dataDir.toString());
            var ingest = new VideoIngestService(session.getMapper(VideoMapper.class), new MediaStore(props), mock(DouyinHttp.class));
            String caption = "完整中文文案📹，保留换行与 #话题标签\n".repeat(4000);
            assertThat(caption.getBytes(StandardCharsets.UTF_8).length).isGreaterThan(65_535);
            var work = JsonUtils.newObject().put("aweme_id", "9999999999999999991").put("desc", caption);
            Video inserted = ingest.save(1L, work);
            assertThat(inserted.getTitle()).isEqualTo(caption);
            assertThat(inserted.getId()).isPositive();

            String updatedCaption = caption + "更新后的结尾🎬";
            Video updated = ingest.save(1L, work.put("desc", updatedCaption));
            assertThat(updated.getId()).isEqualTo(inserted.getId());
            assertThat(updated.getTitle()).isEqualTo(updatedCaption);
            work.remove("desc");
            assertThat(ingest.save(1L, work).getTitle()).isEmpty();

            // 扩容后仍保留旧字段的空字符串默认值。
            try (var statement = session.getConnection().createStatement()) {
                statement.executeUpdate("INSERT INTO video (aweme_id,creator_id) VALUES ('9999999999999999992',1)");
                try (var rows = statement.executeQuery("SELECT title FROM video WHERE aweme_id='9999999999999999992'")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getString(1)).isEmpty();
                }
            }
            session.rollback();
        }
    }
}
