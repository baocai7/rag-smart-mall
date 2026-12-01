// 声明向量模型超时配置所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 *：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.*;
// 引入 EmbeddingTimeoutSettingsService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.EmbeddingTimeoutSettingsService;
// 引入 EmbeddingTimeoutSettingsRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.EmbeddingTimeoutSettingsRepository;
// 引入 EmbeddingRequestTimeoutDefaults：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.EmbeddingRequestTimeoutDefaults;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.*;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.*;
// 引入 TraceIdGenerator：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 *：处理业务时间、时区及有效期。
import java.time.*;
// 引入 *：使用集合、可选值、编码及文本工具。
import java.util.*;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 *：识别数据库访问失败与约束冲突。
import org.springframework.dao.*;
// 引入 *：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.*;

// 覆盖向量模型超时配置的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class EmbeddingTimeoutSettingsServiceTests {
    // 创建向量模型超时配置数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    final EmbeddingTimeoutSettingsRepository repository=mock(EmbeddingTimeoutSettingsRepository.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 取得向量模型超时配置对象，保存为向量模型超时配置应用服务供后续使用。
    final EmbeddingTimeoutSettingsService service=new EmbeddingTimeoutSettingsService(repository,new EmbeddingRequestTimeoutDefaults(Duration.ofMillis(1500)),principals,new TraceIdGenerator());
    // version。
    EmbeddingTimeoutSettingsRepository.Version version(int n,String json,boolean sensitive,String status){return new EmbeddingTimeoutSettingsRepository.Version(800+n,n,json,sensitive,status,Instant.parse("2026-10-26T12:00:00Z"));}
    // 准备向量模型超时配置测试所需身份、数据或模拟依赖，使场景具备确定前置条件。
    void authorize(){when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))));when(repository.mayManage(7)).thenReturn(true);}
    // 执行指定测试操作，核对 API 异常类型及业务错误码。
    void code(org.assertj.core.api.ThrowableAssert.ThrowingCallable action,ErrorCode code){assertThatThrownBy(action).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(code);}
    // 验证未发布数据库配置时保留部署超时的原始精度，且读取不写数据库。
    @Test void absencePreservesPreciseDeploymentTimeoutWithoutWrites(){when(repository.active()).thenReturn(Optional.empty());assertThat(service.current()).isEqualTo(Duration.ofMillis(1500));verify(repository,never()).insert(anyInt(),anyString(),anyLong());}
    // 验证只公开类型化配置及历史，不向接口暴露原始 JSON。
    @Test void typedActiveDocumentAndHistoryAreExposedWithoutRawJson(){authorize();var v=version(2,"{\"requestTimeoutSeconds\":3}",false,"ACTIVE");when(repository.active()).thenReturn(Optional.of(v));when(repository.history()).thenReturn(List.of(v));var s=service.read();assertThat(s.effective().requestTimeout()).isEqualTo(Duration.ofSeconds(3));assertThat(s.deploymentDefaultTimeout()).isEqualTo(Duration.ofMillis(1500));assertThat(s.effective().source()).isEqualTo("DATABASE_ACTIVE");assertThatThrownBy(()->s.history().clear()).isInstanceOf(UnsupportedOperationException.class);}
    // 验证高权限缓存声明不能替代实时数据库权限。
    @Test void highCachedClaimsDoNotReplaceCurrentDatabasePermission(){authorize();when(repository.mayManage(7)).thenReturn(false);code(()->service.read(),ErrorCode.ACCESS_DENIED);code(()->service.publish(0,3),ErrorCode.ACCESS_DENIED);verify(repository,never()).active();}
    // 验证匿名请求不能读取管理配置或发布新版本。
    @Test void anonymousCannotReadOrPublish(){when(principals.current()).thenReturn(Optional.empty());code(()->service.read(),ErrorCode.UNAUTHORIZED);code(()->service.publish(0,3),ErrorCode.UNAUTHORIZED);verifyNoInteractions(repository);}
    // 验证发布一个新配置版本，并按约定时长字段写入审计。
    @Test void publicationChangesOneVersionAndAuditsTypedDurations(){authorize();when(repository.active()).thenReturn(Optional.of(version(1,"{\"requestTimeoutSeconds\":6}",false,"ACTIVE")));when(repository.retire(1)).thenReturn(true);when(repository.nextVersion()).thenReturn(2);when(repository.insert(2,"{\"requestTimeoutSeconds\":3}",7)).thenReturn(version(2,"{\"requestTimeoutSeconds\":3}",false,"ACTIVE"));assertThat(service.publish(1,3).version()).isEqualTo(2);var order=inOrder(repository);order.verify(repository).retire(1);order.verify(repository).insert(2,"{\"requestTimeoutSeconds\":3}",7);order.verify(repository).audit(eq(7L),anyString(),eq(802L),eq("{\"requestTimeout\":\"PT6S\"}"),eq("{\"requestTimeout\":\"PT3S\"}"));}
    // 验证旧版本不匹配或退役条件更新失败时不插入新版本。
    @Test void staleVersionAndLostRetireCasCannotInsert(){authorize();when(repository.active()).thenReturn(Optional.of(version(1,"{\"requestTimeoutSeconds\":6}",false,"ACTIVE")));code(()->service.publish(0,3),ErrorCode.STATE_CONFLICT);when(repository.retire(1)).thenReturn(false);code(()->service.publish(1,3),ErrorCode.STATE_CONFLICT);verify(repository,never()).insert(anyInt(),anyString(),anyLong());}
    // 验证首次发布的唯一生效版本约束竞争转换为冲突。
    @Test void initialUniqueActiveConflictIs409(){authorize();when(repository.active()).thenReturn(Optional.empty());when(repository.nextVersion()).thenReturn(1);when(repository.insert(anyInt(),anyString(),anyLong())).thenThrow(new DuplicateKeyException("synthetic"));code(()->service.publish(0,3),ErrorCode.STATE_CONFLICT);verify(repository,never()).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());}
    // 验证配置文档损坏或被标为敏感时不得继续返回有效值。
    @Test void malformedAndSensitiveActiveDocumentsFailClosed(){for(String json:List.of("{}","{\"requestTimeoutSeconds\":2}","{\"requestTimeoutSeconds\":61}","{\"requestTimeoutSeconds\":3.0}","{\"requestTimeoutSeconds\":\"3\"}","{\"requestTimeoutSeconds\":3,\"extra\":1}","{\"requestTimeoutSeconds\":3,\"requestTimeoutSeconds\":4}","{\"requestTimeoutSeconds\":3} {}")){when(repository.active()).thenReturn(Optional.of(version(1,json,false,"ACTIVE")));code(()->service.current(),ErrorCode.DEPENDENCY_UNAVAILABLE);}when(repository.active()).thenReturn(Optional.of(version(1,null,true,"ACTIVE")));code(()->service.current(),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    // 验证数据库读取失败不得被当作部署默认值返回。
    @Test void databaseFaultDoesNotBecomeDeploymentDefault(){when(repository.active()).thenThrow(new DataAccessResourceFailureException("synthetic"));code(()->service.current(),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    // 验证运行时读取使用独立事务，发布具有写事务边界。
    @Test void currentReadIsIndependentAndPublicationIsTransactional()throws Exception{var t=EmbeddingTimeoutSettingsService.class.getMethod("current").getAnnotation(Transactional.class);assertThat(t.propagation()).isEqualTo(Propagation.REQUIRES_NEW);assertThat(t.isolation()).isEqualTo(Isolation.READ_COMMITTED);assertThat(EmbeddingTimeoutSettingsService.class.getMethod("read").getAnnotation(Transactional.class).isolation()).isEqualTo(Isolation.READ_COMMITTED);assertThat(EmbeddingTimeoutSettingsService.class.getMethod("publish",int.class,int.class).getAnnotation(Transactional.class).readOnly()).isFalse();}
    // 回归场景 publicationBoundsAreStrictAndDeploymentPrecisionIsPreserved：核对参数校验失败错误。
    @Test void publicationBoundsAreStrictAndDeploymentPrecisionIsPreserved(){code(()->service.publish(-1,3),ErrorCode.VALIDATION_FAILED);code(()->service.publish(0,2),ErrorCode.VALIDATION_FAILED);code(()->service.publish(0,61),ErrorCode.VALIDATION_FAILED);code(()->service.publish(Integer.MAX_VALUE,3),ErrorCode.VALIDATION_FAILED);assertThatThrownBy(()->new EmbeddingRequestTimeoutDefaults(Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);}
    // 准备有效配置及历史记录，供返回前权限复核场景使用。
    private void prepareAuthorityRead() {
        // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
        authorize();
        // 取得当前表达式确定的业务值，保存为单条查询结果供后续使用。
        var row=version(1,"{\"requestTimeoutSeconds\":3}",false,"ACTIVE");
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
        when(repository.insert(1,"{\"requestTimeoutSeconds\":3}",7)).thenReturn(version(1,"{\"requestTimeoutSeconds\":3}",false,"ACTIVE"));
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
        when(repository.active()).thenReturn(Optional.of(version(1,"{\"requestTimeoutSeconds\":3}",false,"ACTIVE")),Optional.of(version(2,"{\"requestTimeoutSeconds\":3}",false,"ACTIVE")));
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(),ErrorCode.STATE_CONFLICT);
    }
    // 验证审计写入后再次检查当前权限，撤权时发布不能成功。
    @Test void publicationRechecksCurrentGrantAfterTheAuditWrite() {
        // 准备可插入新版本的状态，供发布后的权限复核场景使用。
        prepareAuthorityPublish();when(repository.mayManage(7)).thenReturn(true,false);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.publish(0,3),ErrorCode.ACCESS_DENIED);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    // 验证发布末尾的数据库授权检查失败时不得报告成功。
    @Test void publicationFinalDatabaseFailureIsNotSuccessful() {
        // 准备可插入新版本的状态，供发布后的权限复核场景使用。
        prepareAuthorityPublish();when(repository.mayManage(7)).thenReturn(true).thenThrow(new DataAccessResourceFailureException("synthetic private settings diagnostic"));
        // 校验健康状态只使用允许的公开编码。
        code(()->service.publish(0,3),ErrorCode.DEPENDENCY_UNAVAILABLE);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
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
        code(()->service.publish(0,3),ErrorCode.ACCESS_DENIED);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    // 验证成功发布前必须在写审计之后再做实时授权检查。
    @Test void successfulPublicationChecksTheCurrentGrantAfterAudit() {
        // 准备可插入新版本的状态，供发布后的权限复核场景使用。
        prepareAuthorityPublish();assertThat(service.publish(0,3).version()).isEqualTo(1);
        // 取得ordered经 verify 处理得到的业务值，保存为ordered供后续使用。
        var ordered=inOrder(repository);ordered.verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());ordered.verify(repository).mayManage(7);
    }
}
