package com.zhishiku.module.knowledge.service;

import com.zhishiku.module.knowledge.entity.KnowledgeEntry;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Repository;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class KnowledgeEntryStore implements InitializingBean {
    private final JdbcTemplate jdbc;
    private final Environment environment;

    @Override public void afterPropertiesSet() {
        if ("never".equals(environment.getProperty("spring.sql.init.mode"))) return;
        new ResourceDatabasePopulator(new ClassPathResource("db/migrations/20261022_knowledge_workspace.sql"))
                .execute(java.util.Objects.requireNonNull(jdbc.getDataSource()));
    }

    /** The transaction owns this row until commit, including across backend instances. */
    public void lock() { jdbc.queryForObject("SELECT entry_key FROM knowledge_entry WHERE entry_key='workspace-lock' FOR UPDATE", String.class); }

    public List<KnowledgeEntry> all() {
        return jdbc.query("SELECT * FROM knowledge_entry WHERE entry_kind <> 'lock' ORDER BY entry_key", (rs, row) -> {
            KnowledgeEntry e = new KnowledgeEntry();
            e.setKey(rs.getString("entry_key")); e.setKind(rs.getString("entry_kind")); e.setPath(rs.getString("path"));
            e.setTitle(rs.getString("title")); e.setDescription(rs.getString("description"));
            e.setTags(rs.getString("tags")); e.setContent(rs.getString("content"));
            e.setUpdateTime(rs.getTimestamp("update_time").toLocalDateTime()); return e;
        });
    }

    public void save(KnowledgeEntry e) {
        e.setUpdateTime(LocalDateTime.now());
        jdbc.update("""
            INSERT INTO knowledge_entry (entry_key,entry_kind,path,title,description,tags,content,update_time)
            VALUES (?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE entry_kind=VALUES(entry_kind),path=VALUES(path),
            title=VALUES(title),description=VALUES(description),tags=VALUES(tags),content=VALUES(content),update_time=VALUES(update_time)
            """, e.getKey(), e.getKind(), e.getPath(), e.getTitle(), e.getDescription(), e.getTags(), e.getContent(), Timestamp.valueOf(e.getUpdateTime()));
    }
}
