// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;

// 引入 KnowledgeVersionActionReceiptService：用原始明确确认的操作查询历史提交回执，在读取前后核验当前发布权限。
import com.example.smartmall.knowledge.application.KnowledgeVersionActionReceiptService;
// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 CurrentPrincipal：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 Set：集合、可选值及数据校验。
import java.util.Set;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 DataAccessResourceFailureException：DataAccessResourceFailureException 提供的类型或方法支持。
import org.springframework.dao.DataAccessResourceFailureException;
// 引入 TransactionSystemException：Spring 事务边界与隔离控制。
import org.springframework.transaction.TransactionSystemException;

// 验证用原始明确确认的操作查询历史提交回执，在读取前后核验当前发布权限的正常路径、边界与失败保护。
class KnowledgeVersionActionReceiptServiceTests {
    // 创建 publishers 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeVersionLifecycleRepository publishers = mock(KnowledgeVersionLifecycleRepository.class);
    // 创建 receipts 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeVersionActionReceiptRepository receipts = mock(KnowledgeVersionActionReceiptRepository.class);
    // 建立 service（当前接口依赖的业务服务）：KnowledgeVersionActionReceiptService 数据。
    final KnowledgeVersionActionReceiptService service = new KnowledgeVersionActionReceiptService(publishers, receipts);
    // 建立 actor（当前操作身份）：CurrentPrincipal 数据。
    final CurrentPrincipal actor = new CurrentPrincipal(7, Set.of("PLATFORM_ADMIN"), Set.of("knowledge:manage"));
    // 建立 consent（用户对目标、操作及源版本的明确确认）：KnowledgeVersionActionConsent 数据。
    final KnowledgeVersionActionConsent consent = new KnowledgeVersionActionConsent(2, 4,
            // 将确认动作固定为 DISABLE，并绑定版本和源版本，不传回滚原因。
            KnowledgeVersionActionConsent.Operation.DISABLE, "DISABLE_KNOWLEDGE_VERSION:2:4", null);

    // 测试 observeUsesShortReadCommittedReadTransaction：入口使用有界 READ_COMMITTED 短事务。
    @Test void observeUsesShortReadCommittedReadTransaction() throws Exception {
        // 计算并保存 transaction（事务配置）：com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionActionReceiptRepository.class。
        var transaction = com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionActionReceiptRepository.class
                // 通过反射定位业务入口，随后检查独立短事务和隔离级别。
                .getMethod("observe", long.class, KnowledgeVersionActionConsent.class)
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

    // 验证缺少有效操作用户时不得读取历史回执或授权数据。
    @Test void missingActorStopsBeforeAnyRead() {
        // 提取或归一化稳定错误分类，避免暴露底层异常内容。
        code(() -> service.observe(null, consent), ErrorCode.UNAUTHORIZED);
        // 提取或归一化稳定错误分类，避免暴露底层异常内容。
        code(() -> service.observe(new CurrentPrincipal(0, Set.of(), Set.of()), consent), ErrorCode.UNAUTHORIZED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(publishers, receipts);
    }
    // 验证缺少原始操作确认时不得查询历史提交回执。
    @Test void missingConsentStopsBeforeAnyRead() {
        // 提取或归一化稳定错误分类，避免暴露底层异常内容。
        code(() -> service.observe(actor, null), ErrorCode.VALIDATION_FAILED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(publishers, receipts);
    }
    // 验证缓存身份中的发布权限不能替代数据库当前授权。
    @Test void cachedPrincipalCannotReplaceCurrentPublicationGrant() {
        // 提取或归一化稳定错误分类，避免暴露底层异常内容。
        code(() -> service.observe(actor, consent), ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(receipts);
    }
    // 测试 rechecksCurrentAuthorityAfterReadingWithoutChangingObservation：当前有效授权必须优先于旧身份快照。
    @Test void rechecksCurrentAuthorityAfterReadingWithoutChangingObservation() {
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；本场景返回 "PRODUCT_OPERATOR", "PLATFORM_ADMIN"。
        when(publishers.currentPublisherRole(7)).thenReturn("PRODUCT_OPERATOR", "PLATFORM_ADMIN");
        // 建立 observed（observed）：历史提交回执及另外观测到的当前源版本和内容状态。
        var observed = new KnowledgeVersionActionObservation("UNCONFIRMED", null, "ACTIVE", 4);
        // 模拟 读取匹配原始确认内容的历史结果或探测私有对象当前事实；本场景返回 observed。
        when(receipts.observe(7, consent)).thenReturn(observed);
        // 检查读取匹配原始确认内容的历史结果或探测私有对象当前事实；要求与原结果为同一对象 observed。
        assertThat(service.observe(actor, consent)).isSameAs(observed);
        // 计算并保存 order（order）：inOrder(publishers, receipts)（版本发布权限与生命周期仓储、历史提交回执仓储）。
        var order = inOrder(publishers, receipts);
        // 确认按顺序调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        order.verify(publishers).currentPublisherRole(7);
        // 确认按顺序调用：读取匹配原始确认内容的历史结果或探测私有对象当前事实。
        order.verify(receipts).observe(7, consent);
        // 确认按顺序调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        order.verify(publishers).currentPublisherRole(7);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoMoreInteractions(publishers, receipts);
    }
    // 测试 revocationAfterReadingWithholdsReceipt：当前权限在处理中撤销时必须阻止成功结果。
    @Test void revocationAfterReadingWithholdsReceipt() {
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；本场景返回 "PRODUCT_OPERATOR", null。
        when(publishers.currentPublisherRole(7)).thenReturn("PRODUCT_OPERATOR", null);
        // 模拟 读取匹配原始确认内容的历史结果或探测私有对象当前事实；本场景返回 历史提交回执及另外观测到的当前源版本和内容状态。
        when(receipts.observe(7, consent)).thenReturn(new KnowledgeVersionActionObservation("COMMITTED", null, "DISABLED", 5));
        // 提取或归一化稳定错误分类，避免暴露底层异常内容。
        code(() -> service.observe(actor, consent), ErrorCode.ACCESS_DENIED);
    }
    // 测试 databaseOutageNeverBecomesUnconfirmed：外部依赖故障不会变成空结果或成功。
    @Test void databaseOutageNeverBecomesUnconfirmed() {
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；本场景返回 "PLATFORM_ADMIN"。
        when(publishers.currentPublisherRole(7)).thenReturn("PLATFORM_ADMIN");
        // 模拟 读取匹配原始确认内容的历史结果或探测私有对象当前事实；本场景注入依赖失败。
        when(receipts.observe(7, consent)).thenThrow(new DataAccessResourceFailureException("synthetic private JDBC detail"));
        // 提取或归一化稳定错误分类，避免暴露底层异常内容。
        code(() -> service.observe(actor, consent), ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 测试 finalAuthorizationOutageWithholdsReceipt：外部依赖故障不会变成空结果或成功。
    @Test void finalAuthorizationOutageWithholdsReceipt() {
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；本场景返回 "PLATFORM_ADMIN").thenThrow(new TransactionSystemException("synthetic connection")。
        when(publishers.currentPublisherRole(7)).thenReturn("PLATFORM_ADMIN").thenThrow(new TransactionSystemException("synthetic connection"));
        // 提取或归一化稳定错误分类，避免暴露底层异常内容。
        code(() -> service.observe(actor, consent), ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 测试 missingObserveThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingObserveThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取匹配原始确认内容的历史结果或探测私有对象当前事实。
        when(receipts.observe(7, consent)).thenAnswer(i -> {
            // 使用 操作后快照 的 set 处理当前参数，结果用于本段业务约束校验。
            after.set(true);
            // 授权范围内未找到目标。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found.");
        }
        );
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；按当前测试回调模拟处理中状态变化。
        when(publishers.currentPublisherRole(7)).thenAnswer(i -> after.get() ? null : "PLATFORM_ADMIN");
        // 提取或归一化稳定错误分类，避免暴露底层异常内容。
        code(() -> service.observe(actor, consent), ErrorCode.ACCESS_DENIED);
    }
    // 当前授权仍有效而目标缺失时返回原有未找到错误。
    @Test void missingObserveWhenStillAuthorizedIsNotFound() {
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；本场景返回 "PLATFORM_ADMIN"。
        when(publishers.currentPublisherRole(7)).thenReturn("PLATFORM_ADMIN");
        // 模拟 读取匹配原始确认内容的历史结果或探测私有对象当前事实；本场景注入依赖失败。
        when(receipts.observe(7, consent)).thenThrow(new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found."));
        // 提取或归一化稳定错误分类，避免暴露底层异常内容。
        code(() -> service.observe(actor, consent), ErrorCode.RESOURCE_NOT_FOUND);
    }
    // 权限复核后仍保留原有目标缺失消息，不把真实缺失替换为泛化错误。
    @Test void missingObserveKeepsOriginalNotFoundMessage() {
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；本场景返回 "PLATFORM_ADMIN"。
        when(publishers.currentPublisherRole(7)).thenReturn("PLATFORM_ADMIN");
        // 模拟 读取匹配原始确认内容的历史结果或探测私有对象当前事实；本场景注入依赖失败。
        when(receipts.observe(7, consent)).thenThrow(new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found."));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.observe(actor, consent)).isInstanceOf(ApiException.class)
                // 断言固定错误消息为 "Knowledge version was not found."。
                .hasMessage("Knowledge version was not found.");
    }
    // 测试 missingObserveThenAuthorizationLookupFailureIsUnavailable：依赖故障应返回稳定不可用错误且不伪造成功。
    @Test void missingObserveThenAuthorizationLookupFailureIsUnavailable() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取匹配原始确认内容的历史结果或探测私有对象当前事实。
        when(receipts.observe(7, consent)).thenAnswer(i -> {
            // 使用 操作后快照 的 set 处理当前参数，结果用于本段业务约束校验。
            after.set(true);
            // 授权范围内未找到目标。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found.");
        }
        );
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色。
        when(publishers.currentPublisherRole(7)).thenAnswer(i -> {
            // 根据操作后快照判断是否进入本分支（after.get()）；条件触发则向上层传播本次失败，避免报告业务成功。
            if (after.get()) throw new DataAccessResourceFailureException("synthetic private JDBC detail");
            // 返回"PLATFORM_ADMIN"。
            return "PLATFORM_ADMIN";
        }
        );
        // 提取或归一化稳定错误分类，避免暴露底层异常内容。
        code(() -> service.observe(actor, consent), ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 验证无法验证的一致性错误不会被掩盖为目标不存在。
    @Test void inconsistentObserveIsNotConvertedToNotFound() {
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；本场景返回 "PLATFORM_ADMIN"。
        when(publishers.currentPublisherRole(7)).thenReturn("PLATFORM_ADMIN");
        // 模拟 读取匹配原始确认内容的历史结果或探测私有对象当前事实；本场景注入依赖失败。
        when(receipts.observe(7, consent)).thenThrow(new ApiException(ErrorCode.STATE_CONFLICT, "Knowledge action result is inconsistent."));
        // 提取或归一化稳定错误分类，避免暴露底层异常内容。
        code(() -> service.observe(actor, consent), ErrorCode.STATE_CONFLICT);
        // 确认只调用一次：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(publishers, times(1)).currentPublisherRole(7);
    }
    // 验证目标存在且最终授权仍有效时返回原始历史观测结果。
    @Test void foundObserveWhenStillAuthorizedReturnsObservation() {
        // 建立 observed（observed）：历史提交回执及另外观测到的当前源版本和内容状态。
        var observed = new KnowledgeVersionActionObservation("UNCONFIRMED", null, "ACTIVE", 4);
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；本场景返回 "PLATFORM_ADMIN"。
        when(publishers.currentPublisherRole(7)).thenReturn("PLATFORM_ADMIN");
        // 模拟 读取匹配原始确认内容的历史结果或探测私有对象当前事实；本场景返回 observed。
        when(receipts.observe(7, consent)).thenReturn(observed);
        // 检查读取匹配原始确认内容的历史结果或探测私有对象当前事实；要求与原结果为同一对象 observed。
        assertThat(service.observe(actor, consent)).isSameAs(observed);
    }
    // 验证目标缺失后的权限复核被撤销时不再次读取回执。
    @Test void missingObserveDoesNotReadTwiceWhenRevoked() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取匹配原始确认内容的历史结果或探测私有对象当前事实。
        when(receipts.observe(7, consent)).thenAnswer(i -> {
            // 使用 操作后快照 的 set 处理当前参数，结果用于本段业务约束校验。
            after.set(true);
            // 授权范围内未找到目标。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found.");
        }
        );
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；按当前测试回调模拟处理中状态变化。
        when(publishers.currentPublisherRole(7)).thenAnswer(i -> after.get() ? null : "PLATFORM_ADMIN");
        // 提取或归一化稳定错误分类，避免暴露底层异常内容。
        code(() -> service.observe(actor, consent), ErrorCode.ACCESS_DENIED);
        // 确认只调用一次：读取匹配原始确认内容的历史结果或探测私有对象当前事实。
        verify(receipts, times(1)).observe(7, consent);
    }
    // 提取或归一化稳定错误分类，避免暴露底层异常内容。
    void code(org.assertj.core.api.ThrowableAssert.ThrowingCallable work, ErrorCode code) {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(work).isInstanceOf(ApiException.class).satisfies(failure -> {
            // 检查((ApiException) failure).errorCode()（捕获的失败、稳定业务错误码）；要求精确等于 业务编码或错误码。
            assertThat(((ApiException) failure).errorCode()).isEqualTo(code);
            // 检查failure.getMessage()（捕获的失败），下方断言限定预期状态或数据。
            assertThat(failure.getMessage()).doesNotContain("synthetic", "JDBC");
        }
        );
    }
}
