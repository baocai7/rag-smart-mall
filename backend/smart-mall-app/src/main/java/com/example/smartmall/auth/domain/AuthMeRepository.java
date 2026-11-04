package com.example.smartmall.auth.domain;

import java.util.Optional;

public interface AuthMeRepository {

    boolean canReadCatalog(long actorId);

    Optional<AuthMeRecord> findActiveMe(long actorId);

    record AuthMeRecord(long id, String username) {
    }
}
