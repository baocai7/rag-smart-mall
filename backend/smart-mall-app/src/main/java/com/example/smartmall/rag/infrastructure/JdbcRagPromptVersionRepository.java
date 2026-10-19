package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.domain.RagPromptVersion;
import com.example.smartmall.rag.domain.RagPromptVersionRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcRagPromptVersionRepository implements RagPromptVersionRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcRagPromptVersionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<RagPromptVersion> findActiveByTemplateCode(String templateCode) {
        List<RagPromptVersion> versions = jdbcTemplate.query("""
                SELECT v.id, t.template_code, v.version_no, v.content
                  FROM ai_prompt_template t
                  INNER JOIN ai_prompt_version v ON v.template_id = t.id
                 WHERE t.template_code = ?
                   AND t.status = 'ENABLED'
                   AND v.status = 'ACTIVE'
                """, (resultSet, rowNumber) -> new RagPromptVersion(
                resultSet.getLong("id"), resultSet.getString("template_code"),
                resultSet.getInt("version_no"), resultSet.getString("content")), templateCode);
        return versions.stream().findFirst();
    }
}
