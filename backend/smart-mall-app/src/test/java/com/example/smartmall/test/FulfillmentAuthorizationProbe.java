package com.example.smartmall.test;

import com.example.smartmall.auth.domain.RbacCache;
import java.util.Set;
import org.springframework.context.ApplicationContext;

/** Observes synthetic authorization cache state without coupling business-module tests to auth internals. */
public final class FulfillmentAuthorizationProbe {
    private FulfillmentAuthorizationProbe() { }

    public static Set<String> roles(ApplicationContext context,long userId) {
        return Set.copyOf(context.getBean(RbacCache.class).find(userId).orElseThrow().roles());
    }

    public static Set<String> permissions(ApplicationContext context,long userId) {
        return Set.copyOf(context.getBean(RbacCache.class).find(userId).orElseThrow().permissions());
    }
}
