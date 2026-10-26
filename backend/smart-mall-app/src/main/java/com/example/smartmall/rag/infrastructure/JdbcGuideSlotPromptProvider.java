package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.application.GuideSlotPromptProvider;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcGuideSlotPromptProvider implements GuideSlotPromptProvider {
    private final JdbcTemplate jdbc;
    public JdbcGuideSlotPromptProvider(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @Override @Transactional(readOnly=true)
    public Optional<Prompt> active(){
        var found=jdbc.query("""
                SELECT v.id,v.version_no,v.content,v.content_hash
                FROM ai_prompt_template t JOIN ai_prompt_version v ON v.template_id=t.id
                WHERE t.template_code=? AND t.status='ENABLED' AND v.status='ACTIVE'
                """,(rs,row)->{
                    String content=rs.getString("content");
                    try {
                        if (content==null || !MessageDigest.isEqual(rs.getBytes("content_hash"),
                                MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8)))) {
                            throw new IllegalStateException("Guide extraction prompt hash is invalid.");
                        }
                    }catch(java.security.NoSuchAlgorithmException ex){throw new IllegalStateException("SHA-256 is required.");}
                    return new Prompt(rs.getLong("id"),rs.getInt("version_no"),content);
                },TEMPLATE_CODE);
        if (found.size()>1) throw new IllegalStateException("Guide extraction prompt is ambiguous.");
        return found.stream().findFirst();
    }
}
