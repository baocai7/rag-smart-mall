package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.knowledge.application.KnowledgeManagementAuthorization;
import com.example.smartmall.knowledge.domain.KnowledgeManagementAccess;
import com.example.smartmall.shared.security.*;
import com.example.smartmall.shared.error.*;
import java.util.*;
import org.junit.jupiter.api.*;

class KnowledgeManagementAuthorizationTests {
    final KnowledgeManagementAccess access=mock(KnowledgeManagementAccess.class);
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    final KnowledgeManagementAuthorization authorization=new KnowledgeManagementAuthorization(access,principals);
    @BeforeEach void principal(){when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("CACHED_ROLE"),Set.of("knowledge:manage"))));}
    @Test void currentManagerRoleUsesShortReadCommittedReadTransaction() throws Exception {
        var transaction = com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeManagementAccess.class
                .getMethod("currentManagerRole", long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(transaction).isNotNull();
        assertThat(transaction.readOnly()).isTrue();
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        assertThat(transaction.timeout()).isEqualTo(5);
    }
    @Test void currentSqlRoleWinsOverCachedRole(){when(access.currentManagerRole(7)).thenReturn("CUSTOMER_SERVICE");assertThat(authorization.requireManager()).isEqualTo(new KnowledgeManagementAuthorization.Manager(7,"CUSTOMER_SERVICE"));}
    @Test void missingPrincipalIsUnauthorized(){when(principals.current()).thenReturn(Optional.empty());expect(authorization::requireManager,ErrorCode.UNAUTHORIZED);verifyNoInteractions(access);}
    @Test void cachedGrantCannotReplaceCurrentAuthority(){expect(authorization::requireManager,ErrorCode.ACCESS_DENIED);}
    @Test void changedPrincipalCannotCompleteEarlierAdmission(){when(access.currentManagerRole(7)).thenReturn("PRODUCT_OPERATOR");expect(() -> authorization.recheck(new KnowledgeManagementAuthorization.Manager(8,"PRODUCT_OPERATOR")),ErrorCode.ACCESS_DENIED);}
    @Test void authorizationDependencyFailureIsSanitized(){when(access.currentManagerRole(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));expect(authorization::requireManager,ErrorCode.DEPENDENCY_UNAVAILABLE);}
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action,ErrorCode code){assertThatThrownBy(action).isInstanceOf(ApiException.class).satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(code)).hasMessageNotContaining("private SQL");}
}
