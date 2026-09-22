package com.example.smartmall.auth.application;

import com.example.smartmall.auth.domain.AuthorizationSnapshot;
import com.example.smartmall.auth.domain.RbacCache;
import com.example.smartmall.auth.domain.RbacRepository;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RbacService {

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
}
