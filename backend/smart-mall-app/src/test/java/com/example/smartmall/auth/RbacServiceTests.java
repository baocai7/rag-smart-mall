package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.smartmall.auth.application.RbacService;
import com.example.smartmall.auth.domain.AuthorizationSnapshot;
import com.example.smartmall.auth.domain.RbacCache;
import com.example.smartmall.auth.domain.RbacRepository;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RbacServiceTests {

    private static final long USER_ID = 42L;
    private static final AuthorizationSnapshot SNAPSHOT = new AuthorizationSnapshot(
            USER_ID,
            "rbac_user",
            Set.of("CUSTOMER"),
            Set.of("catalog:read"));

    @Mock
    private RbacRepository repository;

    @Mock
    private RbacCache cache;

    @Test
    void cacheHitDoesNotReadMysql() {
        when(cache.find(USER_ID)).thenReturn(Optional.of(SNAPSHOT));
        RbacService service = new RbacService(repository, cache);

        assertThat(service.findActiveAuthorization(USER_ID)).contains(SNAPSHOT);

        verify(repository, never()).findActiveAuthorization(USER_ID);
    }

    @Test
    void cacheMissLoadsMysqlAndCachesSnapshot() {
        when(cache.find(USER_ID)).thenReturn(Optional.empty());
        when(repository.findActiveAuthorization(USER_ID)).thenReturn(Optional.of(SNAPSHOT));
        RbacService service = new RbacService(repository, cache);

        assertThat(service.findActiveAuthorization(USER_ID)).contains(SNAPSHOT);

        verify(cache).put(SNAPSHOT);
    }

    @Test
    void explicitInvalidationDelegatesToCache() {
        RbacService service = new RbacService(repository, cache);

        service.invalidate(USER_ID);

        verify(cache).invalidate(USER_ID);
    }
}
