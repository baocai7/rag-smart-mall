// 声明知识检索阈值与召回数量配置所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 *：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.*;
// 引入 KnowledgeRetrievalSettingsService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.KnowledgeRetrievalSettingsService;
// 引入 KnowledgeRetrievalSettingsRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.KnowledgeRetrievalSettingsRepository;
// 引入 KnowledgeRetrievalSettings：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.KnowledgeRetrievalSettings;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.*;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.*;
// 引入 TraceIdGenerator：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 Instant：处理业务时间、时区及有效期。
import java.time.Instant;
// 引入 *：使用集合、可选值、编码及文本工具。
import java.util.*;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 *：识别数据库访问失败与约束冲突。
import org.springframework.dao.*;
// 引入 *：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.*;

// 覆盖知识检索阈值与召回数量配置的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class KnowledgeRetrievalSettingsServiceTests {
    // 创建知识检索阈值与召回数量配置数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    final KnowledgeRetrievalSettingsRepository repository=mock(KnowledgeRetrievalSettingsRepository.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 取得知识检索阈值与召回数量配置对象，保存为知识检索阈值与召回数量配置应用服务供后续使用。
    final KnowledgeRetrievalSettingsService service=new KnowledgeRetrievalSettingsService(repository,new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),5,10),principals,new TraceIdGenerator());
    // version。
    KnowledgeRetrievalSettingsRepository.Version version(int n,String json,boolean sensitive,String status) {
        // 构造并返回Version对象，字段按下方实参组织。
        return new KnowledgeRetrievalSettingsRepository.Version(900+n,n,json,sensitive,status,Instant.parse("2026-10-26T12:00:00Z"));
    }
    // 准备知识检索阈值与召回数量配置测试所需身份、数据或模拟依赖，使场景具备确定前置条件。
    void authorize() {when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))));when(repository.mayManage(7)).thenReturn(true);}
    // 执行指定测试操作，核对 API 异常类型及业务错误码。
    void code(org.assertj.core.api.ThrowableAssert.ThrowingCallable action,ErrorCode code) {
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(action).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(code);
    }
    // 验证没有生效数据库配置时使用部署默认值，读取不产生配置写入。
    @Test void absenceUsesDeploymentDefaultsWithoutWriting() {
        // 设定模拟依赖对读取当前生效的配置版本的返回值，准备当前场景所需前提。
        when(repository.active()).thenReturn(Optional.empty());
        // 断言实际值等于预期 new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),5,10)，核对当前场景的业务结果。
        assertThat(service.current()).isEqualTo(new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),5,10));
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository,never()).insert(anyInt(),anyString(),anyLong());
    }
    // 验证返回类型化的有效配置与受约束的历史记录。
    @Test void readsTypedEffectiveAndBoundedHistory() {
        // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
        authorize();var v=version(2,"{\"similarityThreshold\":0.72,\"bm25TopK\":1,\"knnTopK\":10}",false,"ACTIVE");
        // 设定模拟依赖对读取当前生效的配置版本的返回值，准备当前场景所需前提。
        when(repository.active()).thenReturn(Optional.of(v));when(repository.history()).thenReturn(List.of(v));
        // 取得读取知识检索阈值与召回数量配置并组织返回快照的结果，保存为本次处理结果供后续使用。
        var result=service.read();assertThat(result.effective().version()).isEqualTo(2);assertThat(result.effective().source()).isEqualTo("DATABASE_ACTIVE");
        // 断言实际值等于预期 new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),1,10)，核对当前场景的业务结果。
        assertThat(result.effective().limits()).isEqualTo(new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),1,10));assertThat(result.history()).hasSize(1);
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->result.history().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    // 验证令牌中即使带有高权限声明，也必须取得当前数据库授权。
    @Test void databaseAuthorizationIsRequiredEvenWithHighClaims() {
        // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
        authorize();when(repository.mayManage(7)).thenReturn(false);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.publish(0,new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),1,10)),ErrorCode.ACCESS_DENIED);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(),ErrorCode.ACCESS_DENIED);verify(repository,never()).active();
    }
    // 验证匿名请求不能读取管理配置或发布新版本。
    @Test void anonymousCannotReadOrPublish() {
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.empty());
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(),ErrorCode.UNAUTHORIZED);code(()->service.publish(0,new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),1,10)),ErrorCode.UNAUTHORIZED);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(repository);
    }
    // 验证发布时退役预期旧版本，审计只保存约定的类型化字段。
    @Test void publicationRetiresExpectedVersionAndAuditsOnlyTypedValues() {
        // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
        authorize();when(repository.active()).thenReturn(Optional.of(version(1,"{\"similarityThreshold\":0.72,\"bm25TopK\":5,\"knnTopK\":10}",false,"ACTIVE")));
        // 设定模拟依赖对按预期旧版本退役生效配置，用影响行数判定并发冲突的返回值，准备当前场景所需前提。
        when(repository.retire(1)).thenReturn(true);when(repository.nextVersion()).thenReturn(2);
        // 设定模拟依赖对持久化新的配置版本并返回记录的返回值，准备当前场景所需前提。
        when(repository.insert(eq(2),anyString(),eq(7L))).thenReturn(version(2,"{\"similarityThreshold\":0.72,\"bm25TopK\":3,\"knnTopK\":10}",false,"ACTIVE"));
        // 断言实际值等于预期 2，核对当前场景的业务结果。
        assertThat(service.publish(1,new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),3,10)).version()).isEqualTo(2);
        // 取得order经 verify 处理得到的业务值，保存为order供后续使用。
        var order=inOrder(repository);order.verify(repository).retire(1);order.verify(repository).insert(2,"{\"similarityThreshold\":0.72,\"bm25TopK\":3,\"knnTopK\":10}",7);
        // 验证持久化本次操作的审计信息已按预期执行。
        order.verify(repository).audit(eq(7L),anyString(),eq(902L),eq("{\"similarityThreshold\":0.72,\"bm25TopK\":5,\"knnTopK\":10}"),eq("{\"similarityThreshold\":0.72,\"bm25TopK\":3,\"knnTopK\":10}"));
    }
    // 验证旧版本过期或条件更新竞争失败时禁止发布。
    @Test void staleVersionAndLostCasCannotPublish() {
        // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
        authorize();when(repository.active()).thenReturn(Optional.of(version(1,"{\"similarityThreshold\":0.72,\"bm25TopK\":2,\"knnTopK\":10}",false,"ACTIVE")));
        // 校验健康状态只使用允许的公开编码。
        code(()->service.publish(0,new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),1,10)),ErrorCode.STATE_CONFLICT);
        // 设定模拟依赖对按预期旧版本退役生效配置，用影响行数判定并发冲突的返回值，准备当前场景所需前提。
        when(repository.retire(1)).thenReturn(false);code(()->service.publish(1,new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),1,10)),ErrorCode.STATE_CONFLICT);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository,never()).insert(anyInt(),anyString(),anyLong());
    }
    // 验证并发首次发布触发唯一约束时返回冲突。
    @Test void concurrentFirstVersionConstraintConflictIsReportedAs409() {
        // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
        authorize();when(repository.active()).thenReturn(Optional.empty());when(repository.nextVersion()).thenReturn(1);
        // 让指定模拟依赖抛出合成故障，以验证失败时的错误转换及权限边界。
        when(repository.insert(anyInt(),anyString(),anyLong())).thenThrow(new DuplicateKeyException("synthetic"));
        // 校验健康状态只使用允许的公开编码。
        code(()->service.publish(0,new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),1,10)),ErrorCode.STATE_CONFLICT);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verify(repository,never()).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
    }
    // 验证格式损坏或标为敏感的生效配置必须拒绝读取。
    @Test void malformedOrSensitiveActiveValuesFailClosed() {
        // 逐项处理List经 of 处理得到的业务值，使每条记录遵循相同业务规则。
        for(String json:List.of("{}","{\"similarityThreshold\":0.72,\"bm25TopK\":0,\"knnTopK\":10}","{\"similarityThreshold\":0.72,\"bm25TopK\":11,\"knnTopK\":10}","{\"similarityThreshold\":0.72,\"bm25TopK\":1.0,\"knnTopK\":10}","{\"similarityThreshold\":0.72,\"bm25TopK\":\"1\",\"knnTopK\":10}","{\"similarityThreshold\":0.72,\"bm25TopK\":1,\"bm25TopK\":2,\"knnTopK\":10}","{\"similarityThreshold\":0.72,\"bm25TopK\":1,\"extra\":1,\"knnTopK\":10}","{\"similarityThreshold\":0.72,\"bm25TopK\":1,\"knnTopK\":10} {}")) {
            // 设定模拟依赖对读取当前生效的配置版本的返回值，准备当前场景所需前提。
            when(repository.active()).thenReturn(Optional.of(version(1,json,false,"ACTIVE")));code(()->service.current(),ErrorCode.DEPENDENCY_UNAVAILABLE);
        }
        // 设定模拟依赖对读取当前生效的配置版本的返回值，准备当前场景所需前提。
        when(repository.active()).thenReturn(Optional.of(version(1,null,true,"ACTIVE")));code(()->service.current(),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 验证数据库故障不得被伪装成未配置并回退默认值。
    @Test void databaseFaultCannotBeDisguisedAsDefaults() {
        // 让指定模拟依赖抛出合成故障，以验证失败时的错误转换及权限边界。
        when(repository.active()).thenThrow(new DataAccessResourceFailureException("synthetic"));code(()->service.current(),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 验证运行时配置读取使用独立事务，发布在运行时异常时回滚。
    @Test void currentReadHasIndependentTransactionAndPublicationRollsBackRuntimeErrors()throws Exception {
        // 取得class经 getMethod 处理得到的业务值，保存为当前记录或身份供后续使用。
        var current=KnowledgeRetrievalSettingsService.class.getMethod("current").getAnnotation(Transactional.class);
        // 断言实际值等于预期 Propagation.REQUIRES_NEW，核对当前场景的业务结果。
        assertThat(current.propagation()).isEqualTo(Propagation.REQUIRES_NEW);assertThat(current.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        // 取得class经 getMethod 处理得到的业务值，保存为publish供后续使用。
        var publish=KnowledgeRetrievalSettingsService.class.getMethod("publish",int.class,KnowledgeRetrievalSettings.class).getAnnotation(Transactional.class);
        // 断言实际值等于预期 Isolation.READ_COMMITTED，核对当前场景的业务结果。
        assertThat(publish.readOnly()).isFalse();assertThat(publish.isolation()).isEqualTo(Isolation.READ_COMMITTED);
    }
    // 验证非法预期版本或越界配置值在进入发布前被拒绝。
    @Test void invalidExpectedVersionAndLimitsAreRejected() {
        // 校验健康状态只使用允许的公开编码。
        code(()->service.publish(-1,new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),1,10)),ErrorCode.VALIDATION_FAILED);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.publish(Integer.MAX_VALUE,new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),1,10)),ErrorCode.VALIDATION_FAILED);
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),-1,10)).isInstanceOf(IllegalArgumentException.class);
        // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
        assertThatThrownBy(()->new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),11,10)).isInstanceOf(IllegalArgumentException.class);
    }
    // 准备有效配置及历史记录，供返回前权限复核场景使用。
    private void prepareAuthorityRead() {
        // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
        authorize();
        // 取得当前表达式确定的业务值，保存为单条查询结果供后续使用。
        var row=version(1,"{\"similarityThreshold\":0.72,\"bm25TopK\":7,\"knnTopK\":10}",false,"ACTIVE");
        // 设定模拟依赖对读取当前生效的配置版本的返回值，准备当前场景所需前提。
        when(repository.active()).thenReturn(Optional.of(row));
        // 设定模拟依赖对读取按版本排列的配置历史的返回值，准备当前场景所需前提。
        when(repository.history()).thenReturn(List.of(row));
    }
    // 准备可插入新版本的状态，供发布后的权限复核场景使用。
    private void prepareAuthorityPublish() {
        // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
        authorize();
        // 设定模拟依赖对读取当前生效的配置版本的返回值，准备当前场景所需前提。
        when(repository.active()).thenReturn(Optional.empty());
        // 设定模拟依赖对计算后续配置版本号的返回值，准备当前场景所需前提。
        when(repository.nextVersion()).thenReturn(1);
        // 设定模拟依赖对持久化新的配置版本并返回记录的返回值，准备当前场景所需前提。
        when(repository.insert(1,"{\"similarityThreshold\":0.72,\"bm25TopK\":7,\"knnTopK\":10}",7)).thenReturn(version(1,"{\"similarityThreshold\":0.72,\"bm25TopK\":7,\"knnTopK\":10}",false,"ACTIVE"));
    }
    // 验证读取中权限被撤销时不返回已构造的管理快照。
    @Test void managementReadWithholdsSnapshotAfterCurrentGrantRevocation() {
        // 准备有效配置及历史记录，供返回前权限复核场景使用。
        prepareAuthorityRead();when(repository.mayManage(7)).thenReturn(true,false);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(),ErrorCode.ACCESS_DENIED);verify(repository).history();
    }
    // 验证返回前的数据库授权检查失败时不公开快照。
    @Test void managementReadFinalDatabaseFailureIsNotAReadableSnapshot() {
        // 准备有效配置及历史记录，供返回前权限复核场景使用。
        prepareAuthorityRead();when(repository.mayManage(7)).thenReturn(true).thenThrow(new DataAccessResourceFailureException("synthetic private settings diagnostic"));
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(),ErrorCode.DEPENDENCY_UNAVAILABLE);verify(repository).history();
    }
    // 验证最后一次检查仍必须是最初授权的用户。
    @Test void managementReadPinsTheOriginalActorThroughItsLastCheck() {
        // 准备有效配置及历史记录，供返回前权限复核场景使用。
        prepareAuthorityRead();
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))),Optional.of(new CurrentPrincipal(8,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))));
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(8)).thenReturn(true);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(),ErrorCode.ACCESS_DENIED);
    }
    // 验证前后生效配置变化时拒绝返回混合了不同版本的配置与历史。
    @Test void managementReadRejectsAChangedActiveDocumentRatherThanMixingHistory() {
        // 准备有效配置及历史记录，供返回前权限复核场景使用。
        prepareAuthorityRead();
        // 设定模拟依赖对读取当前生效的配置版本的返回值，准备当前场景所需前提。
        when(repository.active()).thenReturn(Optional.of(version(1,"{\"similarityThreshold\":0.72,\"bm25TopK\":7,\"knnTopK\":10}",false,"ACTIVE")),Optional.of(version(2,"{\"similarityThreshold\":0.72,\"bm25TopK\":7,\"knnTopK\":10}",false,"ACTIVE")));
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(),ErrorCode.STATE_CONFLICT);
    }
    // 验证审计写入后再次检查当前权限，撤权时发布不能成功。
    @Test void publicationRechecksCurrentGrantAfterTheAuditWrite() {
        // 准备可插入新版本的状态，供发布后的权限复核场景使用。
        prepareAuthorityPublish();when(repository.mayManage(7)).thenReturn(true,false);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.publish(0,new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),7,10)),ErrorCode.ACCESS_DENIED);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    // 验证发布末尾的数据库授权检查失败时不得报告成功。
    @Test void publicationFinalDatabaseFailureIsNotSuccessful() {
        // 准备可插入新版本的状态，供发布后的权限复核场景使用。
        prepareAuthorityPublish();when(repository.mayManage(7)).thenReturn(true).thenThrow(new DataAccessResourceFailureException("synthetic private settings diagnostic"));
        // 校验健康状态只使用允许的公开编码。
        code(()->service.publish(0,new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),7,10)),ErrorCode.DEPENDENCY_UNAVAILABLE);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    // 验证写审计后切换当前用户身份不能使发布成功。
    @Test void publicationCannotSwitchActorsAfterWritingAudit() {
        // 准备可插入新版本的状态，供发布后的权限复核场景使用。
        prepareAuthorityPublish();
        // 设定模拟依赖对读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源的返回值，准备当前场景所需前提。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))),Optional.of(new CurrentPrincipal(8,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))));
        // 设定模拟依赖对按数据库中当前用户、角色及权限关系核实管理权限的返回值，准备当前场景所需前提。
        when(repository.mayManage(8)).thenReturn(true);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.publish(0,new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),7,10)),ErrorCode.ACCESS_DENIED);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    // 验证成功发布前必须在写审计之后再做实时授权检查。
    @Test void successfulPublicationChecksTheCurrentGrantAfterAudit() {
        // 准备可插入新版本的状态，供发布后的权限复核场景使用。
        prepareAuthorityPublish();assertThat(service.publish(0,new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),7,10)).version()).isEqualTo(1);
        // 取得ordered经 verify 处理得到的业务值，保存为ordered供后续使用。
        var ordered=inOrder(repository);ordered.verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());ordered.verify(repository).mayManage(7);
    }

}
