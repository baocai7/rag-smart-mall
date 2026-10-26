package com.example.smartmall.test;

import com.example.smartmall.auth.domain.AccessTokenIssuer;
import java.util.List;
import org.springframework.context.ApplicationContext;

/** Shared integration fixture: real token issuer; consumers need not depend on auth internals. */
public final class TestAccessTokens {
    private TestAccessTokens() { }

    public static String bearerWithoutRoleClaims(ApplicationContext context, long userId) {
        return "Bearer " + context.getBean(AccessTokenIssuer.class)
                .issue(userId, "synthetic-journey", List.of()).value();
    }

    public static void invalidateAuthorization(ApplicationContext context, long userId) {
        context.getBean(com.example.smartmall.auth.domain.RbacCache.class).invalidate(userId);
    }
}
