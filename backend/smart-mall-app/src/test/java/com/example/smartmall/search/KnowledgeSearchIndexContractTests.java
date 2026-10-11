package com.example.smartmall.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
import org.junit.jupiter.api.Test;

class KnowledgeSearchIndexContractTests {

    @Test
    void namesPhysicalIndexAndReadAliasByVersion() {
        KnowledgeSearchIndexContract contract =
                new KnowledgeSearchIndexContract("smart-mall-dev", 3, 1024, "standard");
        assertEquals("smart-mall-dev_knowledge_chunk_v3", contract.physicalIndexName());
        assertEquals("smart-mall-dev_knowledge_active", contract.readAlias());
    }

    @Test
    void provisioningCannotStartWithoutLockedDimension() {
        assertThrows(IllegalArgumentException.class,
                () -> new KnowledgeSearchIndexContract("smart-mall-dev", 1, null, "standard"));
    }

    @Test
    void rejectsUnsafeIndexPrefix() {
        assertThrows(IllegalArgumentException.class,
                () -> new KnowledgeSearchIndexContract("Smart Mall", 1, 1024, "standard"));
    }
}
