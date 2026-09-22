package com.example.smartmall.auth.domain;

import java.util.Optional;

public interface RbacCache {

    Optional<AuthorizationSnapshot> find(long userId);

    void put(AuthorizationSnapshot snapshot);

    void invalidate(long userId);
}
