// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入 KnowledgeSourceQueryService：校验知识源筛选和分页条件，在查询前后核验当前知识管理权限。
import com.example.smartmall.knowledge.application.KnowledgeSourceQueryService;
// 引入 KnowledgeSourceDetailRepository：定义KnowledgeSourceDetail的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeSourceDetailRepository;
// 引入 KnowledgeSourcePage：封装KnowledgeSource查询的一页条目、总条数及分页边界。
import com.example.smartmall.knowledge.domain.KnowledgeSourcePage;
// 引入 KnowledgeSourceQuery：承载KnowledgeSource经校验的筛选条件与有界分页参数。
import com.example.smartmall.knowledge.domain.KnowledgeSourceQuery;
// 引入 KnowledgeSourceRepository：定义KnowledgeSource的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeSourceRepository;
// 引入 KnowledgeSourceSummary：知识源基础信息、乐观锁版本和内容版本统计。
import com.example.smartmall.knowledge.domain.KnowledgeSourceSummary;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 AtomicReference：线程调度、心跳与并发控制。
import java.util.concurrent.atomic.AtomicReference;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 ParameterizedTest：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 ValueSource：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.provider.ValueSource;
// 引入 KnowledgeManagementAuthorization：以当前登录用户和数据库实时有效角色判定知识管理权限，并在操作完成前重新校验同一身份。
import com.example.smartmall.knowledge.application.KnowledgeManagementAuthorization;
// 引入 CurrentPrincipal：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.*;

// 验证校验知识源筛选和分页条件，在查询前后核验当前知识管理权限的正常路径、边界与失败保护。
class KnowledgeSourceQueryServiceTests {

    // 标记独立业务场景测试。
    @Test
    // 验证省略分页时使用有限默认值，并规范化允许的状态筛选。
    void appliesDefaultsAndNormalizesStatus() {
        // 建立 captured（captured）：AtomicReference 数据。
        AtomicReference<KnowledgeSourceQuery> captured = new AtomicReference<>();
        // 建立 service（当前接口依赖的业务服务）：KnowledgeSourceQueryService 数据。
        KnowledgeSourceQueryService service = new KnowledgeSourceQueryService(query -> {
            // 使用 captured 的 set 处理当前参数，结果用于本段业务约束校验。
            captured.set(query);
            // 返回固定样本或只读集合。
            return new KnowledgeSourcePage(java.util.List.of(), 0, query.page(), query.size());
        }
        // 为该缺失目标测试注入始终返回空结果的查询端口和当前授权服务。
        , id -> null, authorization());

        // 按已校验的范围和分页边界返回业务列表。
        service.list("88010001", " enabled ", null, null);

        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 KnowledgeSourceQuery 数据。
        assertThat(captured.get()).isEqualTo(new KnowledgeSourceQuery(88010001L, "ENABLED", 1, 20));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsInvalidFilterAndPagingValues：非法输入在触及后续业务副作用前被拒绝。
    void rejectsInvalidFilterAndPagingValues() {
        // 建立 service（当前接口依赖的业务服务）：KnowledgeSourceQueryService 数据。
        KnowledgeSourceQueryService service = new KnowledgeSourceQueryService(emptyRepository(), id -> null, authorization());

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list("not-a-number", null, null, null))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 断言安全错误消息包含 "productId"。
                .hasMessageContaining("productId");
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list(null, "ACTIVE", null, null))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 断言安全错误消息包含 "status"。
                .hasMessageContaining("status");
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list(null, null, "0", null))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 断言安全错误消息包含 "page"。
                .hasMessageContaining("page");
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list(null, null, null, "101"))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 断言安全错误消息包含 "size"。
                .hasMessageContaining("size");
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"0","-1","9223372036854775808","18446744073709551615"})
    // 测试 rejectsUnsupportedIds：非法输入或不允许的状态不会进入后续写入。
    void rejectsUnsupportedIds(String id) {
        // 建立 service（当前接口依赖的业务服务）：KnowledgeSourceQueryService 数据。
        var service=new KnowledgeSourceQueryService(emptyRepository(),value -> null,authorization());
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list(id,null,null,null)).isInstanceOf(ApiException.class);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.detail(id)).isInstanceOf(ApiException.class);
    }
    // 测试 authorizationFailurePrecedesTargetLookup：故障保持明确错误与可恢复状态。
    @Test void authorizationFailurePrecedesTargetLookup() {
        // 创建 access 的模拟依赖，用于限定外部交互和故障。
        var access=mock(KnowledgeManagementAuthorization.class);
        // 创建 repo 的模拟依赖，用于限定外部交互和故障。
        var repo=mock(KnowledgeSourceRepository.class);
        // 模拟 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；本场景注入依赖失败。
        when(access.requireManager()).thenThrow(new ApiException(com.example.smartmall.shared.error.ErrorCode.ACCESS_DENIED,"Denied"));
        // 建立 service（当前接口依赖的业务服务）：KnowledgeSourceQueryService 数据。
        var service=new KnowledgeSourceQueryService(repo,id -> null,access);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list(null,null,null,null)).isInstanceOf(ApiException.class);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(repo);
    }
    // 测试 dependencyFailureDoesNotExposeSql：故障保持明确错误与可恢复状态。
    @Test void dependencyFailureDoesNotExposeSql() {
        // 创建 repo 的模拟依赖，用于限定外部交互和故障。
        var repo=mock(KnowledgeSourceRepository.class);
        // 模拟 根据业务可见性与可选条件查询总数和一页数据；本场景注入依赖失败。
        when(repo.findPage(any())).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 建立 service（当前接口依赖的业务服务）：KnowledgeSourceQueryService 数据。
        var service=new KnowledgeSourceQueryService(repo,id -> null,authorization());
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list(null,null,null,null)).isInstanceOf(ApiException.class).hasMessageNotContaining("private SQL");
    }
    // 测试 invalidStatusIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidStatusIsRejectedBeforeAuthorization() {
        // 构造输入字段或业务规则校验失败的错误。
        invalid(null,"ACTIVE",null,null);
    }
    // 测试 invalidPageIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidPageIsRejectedBeforeAuthorization() {
        // 构造输入字段或业务规则校验失败的错误。
        invalid(null,null,"0",null);
    }
    // 测试 invalidSizeIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidSizeIsRejectedBeforeAuthorization() {
        // 构造输入字段或业务规则校验失败的错误。
        invalid(null,null,null,"101");
    }
    // 测试 invalidProductIdIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidProductIdIsRejectedBeforeAuthorization() {
        // 构造输入字段或业务规则校验失败的错误。
        invalid("0",null,null,null);
    }
    // 测试 invalidSourceIdIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidSourceIdIsRejectedBeforeAuthorization() {
        // 创建 access 的模拟依赖，用于限定外部交互和故障。
        var access=mock(KnowledgeManagementAuthorization.class);
        // 创建 repo 的模拟依赖，用于限定外部交互和故障。
        var repo=mock(KnowledgeSourceRepository.class);
        // 创建 details 的模拟依赖，用于限定外部交互和故障。
        var details=mock(KnowledgeSourceDetailRepository.class);
        // 建立 service（当前接口依赖的业务服务）：KnowledgeSourceQueryService 数据。
        var service=new KnowledgeSourceQueryService(repo,details,access);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.detail("0")).isInstanceOfSatisfying(ApiException.class,
                // 传入e的稳定业务错误码，供当前对象映射或边界校验使用。
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(repo,details,access);
    }
    // 测试 detailUsesShortReadCommittedReadTransaction：入口使用有界 READ_COMMITTED 短事务。
    @Test void detailUsesShortReadCommittedReadTransaction() throws Exception {
        // 计算并保存 transaction（事务配置）：通过反射读取指定业务入口，以核对事务边界注解。
        var transaction = KnowledgeSourceQueryService.class.getMethod("detail", String.class)
                // 为当前构造或调用提供事务配置、反射读取的注解。
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 检查事务配置，下方断言限定预期状态或数据。
        assertThat(transaction).isNotNull();
        // 检查transaction.readOnly()（事务配置），下方断言限定预期状态或数据。
        assertThat(transaction.readOnly()).isTrue();
        // 检查transaction.propagation()（事务配置），下方断言限定预期状态或数据。
        assertThat(transaction.propagation())
                // 断言实际值精确等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW（事务配置、反射读取的注解）。
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 检查transaction.isolation()（事务配置），下方断言限定预期状态或数据。
        assertThat(transaction.isolation())
                // 断言实际值精确等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED（事务配置、反射读取的注解）。
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 检查事务配置的执行超时约束；要求精确等于 5。
        assertThat(transaction.timeout()).isEqualTo(5);
    }
    // 测试 detailThenCurrentGrantRevocationWithholdsSource：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void detailThenCurrentGrantRevocationWithholdsSource() {
        // 建立 actor（当前操作身份）：Manager 数据。
        var actor=new KnowledgeManagementAuthorization.Manager(7,"PLATFORM_ADMIN");
        // 创建 access 的模拟依赖，用于限定外部交互和故障。
        var access=mock(KnowledgeManagementAuthorization.class);
        // 创建 details 的模拟依赖，用于限定外部交互和故障。
        var details=mock(KnowledgeSourceDetailRepository.class);
        // 模拟 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；本场景返回 当前操作身份。
        when(access.requireManager()).thenReturn(actor);
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要。
        when(details.findById(12L)).thenAnswer(i->{
            // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景注入依赖失败。
            when(access.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
            // 返回知识源基础信息、乐观锁版本和内容版本统计。
            return new KnowledgeSourceSummary(12L,"CODE",null,"FAQ","Title",null,"ENABLED",1,0,null,null);
        }
        );
        // 建立 service（当前接口依赖的业务服务）：KnowledgeSourceQueryService 数据。
        var service=new KnowledgeSourceQueryService(emptyRepository(),details,access);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.detail("12")).isInstanceOfSatisfying(ApiException.class,
                // 传入e的稳定业务错误码，供当前对象映射或边界校验使用。
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    // 测试 listThenCurrentGrantRevocationWithholdsPage：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void listThenCurrentGrantRevocationWithholdsPage() {
        // 建立 actor（当前操作身份）：Manager 数据。
        var actor=new KnowledgeManagementAuthorization.Manager(7,"PLATFORM_ADMIN");
        // 创建 access 的模拟依赖，用于限定外部交互和故障。
        var access=mock(KnowledgeManagementAuthorization.class);
        // 创建 repo 的模拟依赖，用于限定外部交互和故障。
        var repo=mock(KnowledgeSourceRepository.class);
        // 模拟 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；本场景返回 当前操作身份。
        when(access.requireManager()).thenReturn(actor);
        // 模拟 根据业务可见性与可选条件查询总数和一页数据。
        when(repo.findPage(any())).thenAnswer(i->{
            // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景注入依赖失败。
            when(access.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
            // 返回固定样本或只读集合。
            return new KnowledgeSourcePage(java.util.List.of(),0,1,20);
        }
        );
        // 建立 service（当前接口依赖的业务服务）：KnowledgeSourceQueryService 数据。
        var service=new KnowledgeSourceQueryService(repo,id -> null,access);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list(null,null,null,null)).isInstanceOfSatisfying(ApiException.class,
                // 传入e的稳定业务错误码，供当前对象映射或边界校验使用。
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    // 测试 missingDetailThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingDetailThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 建立 actor（当前操作身份）：Manager 数据。
        var actor=new KnowledgeManagementAuthorization.Manager(7,"PLATFORM_ADMIN");
        // 创建 access 的模拟依赖，用于限定外部交互和故障。
        var access=mock(KnowledgeManagementAuthorization.class);
        // 创建 details 的模拟依赖，用于限定外部交互和故障。
        var details=mock(KnowledgeSourceDetailRepository.class);
        // 模拟 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；本场景返回 当前操作身份。
        when(access.requireManager()).thenReturn(actor);
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要。
        when(details.findById(12L)).thenAnswer(i->{
            // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景注入依赖失败。
            when(access.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
            // 返回空值表示没有可确认的目标或提交结果，调用方必须按缺失分支处理。
            return null;
        }
        );
        // 建立 service（当前接口依赖的业务服务）：KnowledgeSourceQueryService 数据。
        var service=new KnowledgeSourceQueryService(emptyRepository(),details,access);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.detail("12")).isInstanceOfSatisfying(ApiException.class,
                // 传入e的稳定业务错误码，供当前对象映射或边界校验使用。
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    // 构造输入字段或业务规则校验失败的错误。
    private void invalid(String productId,String status,String page,String size) {
        // 创建 access 的模拟依赖，用于限定外部交互和故障。
        var access=mock(KnowledgeManagementAuthorization.class);
        // 创建 repo 的模拟依赖，用于限定外部交互和故障。
        var repo=mock(KnowledgeSourceRepository.class);
        // 建立 service（当前接口依赖的业务服务）：KnowledgeSourceQueryService 数据。
        var service=new KnowledgeSourceQueryService(repo,id -> null,access);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list(productId,status,page,size)).isInstanceOfSatisfying(ApiException.class,
                // 传入e的稳定业务错误码，供当前对象映射或边界校验使用。
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(repo,access);
    }
    // 创建可在处理中切换实时权限的测试授权服务。
    private KnowledgeManagementAuthorization authorization() {
        // 返回KnowledgeManagementAuthorization 数据。
        return new KnowledgeManagementAuthorization(id -> "PRODUCT_OPERATOR",() -> java.util.Optional.of(new CurrentPrincipal(7,java.util.Set.of(),java.util.Set.of())));
    }

    // 构造空知识源仓储，验证查询缺失分支。
    private KnowledgeSourceRepository emptyRepository() {
        // 返回固定样本或只读集合。
        return query -> new KnowledgeSourcePage(java.util.List.of(), 0, query.page(), query.size());
    }
}
