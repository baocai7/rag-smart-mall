package com.example.smartmall.search.application;

import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
import com.example.smartmall.shared.indexing.KnowledgeIndexReadAliasPort;
import org.springframework.stereotype.Service;

@Service
public class KnowledgeIndexReadAliasAdapter implements KnowledgeIndexReadAliasPort {
    private final KnowledgeSearchIndexProvisioner provisioner;

    public KnowledgeIndexReadAliasAdapter(KnowledgeSearchIndexProvisioner provisioner) {
        this.provisioner = provisioner;
    }

    @Override
    public int ensureReadable(String verifiedPhysicalIndex) {
        return provisioner.ensureReadAlias(verifiedPhysicalIndex).version();
    }
}
