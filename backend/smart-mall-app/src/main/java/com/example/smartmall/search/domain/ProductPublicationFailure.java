package com.example.smartmall.search.domain;

/** Fixed publication errors; PUBLISHING never becomes an assumed failed/rolled-back alias. */
public enum ProductPublicationFailure {
    PUBLISH_ALIAS_CONFLICT,PUBLISH_CONTRACT_CHANGED,PUBLISH_COVERAGE_INCOMPLETE,
    PUBLISH_PERMISSION_REVOKED,PUBLISH_DEPENDENCY_UNAVAILABLE,PUBLISH_BATCH_TIMEOUT
}
