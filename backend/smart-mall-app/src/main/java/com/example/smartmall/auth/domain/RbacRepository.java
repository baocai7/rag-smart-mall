package com.example.smartmall.auth.domain;

import java.util.Optional;

public interface RbacRepository {

    Optional<AuthorizationSnapshot> findActiveAuthorization(long userId);
}
