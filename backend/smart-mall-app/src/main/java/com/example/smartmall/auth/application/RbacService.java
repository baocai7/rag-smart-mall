package com.example.smartmall.auth.application;

import com.example.smartmall.auth.domain.AuthorizationSnapshot;
import com.example.smartmall.auth.domain.RbacCache;
import com.example.smartmall.auth.domain.RbacRepository;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class RbacService {

    private static final Logger LOG = LoggerFactory.getLogger(RbacService.class);

    private final RbacRepository repository;
    private final RbacCache cache;

    public RbacService(RbacRepository repository, RbacCache cache) {
        this.repository = repository;
        this.cache = cache;
    }

    @Transactional(readOnly = true)
    public Optional<AuthorizationSnapshot> findActiveAuthorization(long userId) {
        Optional<AuthorizationSnapshot> cached = cache.find(userId);
        if (cached.isPresent()) {
            return cached;
        }

        Optional<AuthorizationSnapshot> loaded = repository.findActiveAuthorization(userId);
        loaded.ifPresent(cache::put);
        return loaded;
    }

    public void invalidate(long userId) {
        cache.invalidate(userId);
    }

    public void invalidateForCommittedChange(long userId) {
        cache.invalidate(userId);
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    cache.invalidate(userId);
                } catch (RuntimeException exception) {
                    LOG.error("rbac_cache_post_commit_invalidation_failed userId={}",
                            Long.toUnsignedString(userId), exception);
                }
            }
        });
    }
}
