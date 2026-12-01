// 声明AI 助手入口开关配置所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 *：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.*;
// 引入 AssistantEntrySettingsService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.AssistantEntrySettingsService;
// 引入 AssistantEntrySettingsRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AssistantEntrySettingsRepository;
// 引入 AssistantEntryFlags：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.AssistantEntryFlags;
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

// 覆盖AI 助手入口开关配置的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AssistantEntrySettingsServiceTests {
    // 创建AI 助手入口开关配置数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    final AssistantEntrySettingsRepository repository=mock(AssistantEntrySettingsRepository.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 取得AI 助手入口开关配置对象，保存为AI 助手入口开关配置应用服务供后续使用。
    final AssistantEntrySettingsService service=new AssistantEntrySettingsService(repository,principals,new TraceIdGenerator());
    // version。
    AssistantEntrySettingsRepository.Version version(int n,String json,boolean sensitive,String status){return new AssistantEntrySettingsRepository.Version(600+n,n,json,sensitive,status,Instant.parse("2026-10-26T12:00:00Z"));}
    // 将类型化配置序列化为只包含约定字段的 JSON。
    String json(boolean chat,boolean guide,boolean guest){return "{\"aiChat\":"+chat+",\"aiGuide\":"+guide+",\"guestAiChat\":"+guest+"}";}
    // 准备AI 助手入口开关配置测试所需身份、数据或模拟依赖，使场景具备确定前置条件。
    void actor(){when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("config:manage"))));when(repository.mayManage(7)).thenReturn(true);}
    // 读取当前生效的配置版本。
    void active(boolean chat,boolean guide,boolean guest){when(repository.active()).thenReturn(Optional.of(version(1,json(chat,guide,guest),false,"ACTIVE")));}
    // 执行指定测试操作，核对 API 异常类型及业务错误码。
    void code(org.assertj.core.api.ThrowableAssert.ThrowingCallable a,ErrorCode c){assertThatThrownBy(a).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(c);}
    // 验证默认配置保持问答、导购和访客入口可用。
    @Test void defaultPreservesExistingChatGuideAndGuestEntry(){when(repository.active()).thenReturn(Optional.empty());when(principals.current()).thenReturn(Optional.empty());service.check(false);service.check(true);assertThat(service.capabilities()).isEqualTo(new AssistantEntryFlags(true,true,true));verify(repository,never()).insert(anyInt(),anyString(),anyLong());}
    // 验证问答和导购开关互不替代。
    @Test void chatAndGuideAreIndependent(){actor();active(false,true,true);code(()->service.check(false),ErrorCode.DEPENDENCY_UNAVAILABLE);service.check(true);active(true,false,true);service.check(false);code(()->service.check(true),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    // 验证访客开关约束两类匿名入口，同时允许已认证用户按各入口开关访问。
    @Test void guestGateCoversBothKindsWithoutBlockingAuthenticatedUser(){active(true,true,false);when(principals.current()).thenReturn(Optional.empty());code(()->service.check(false),ErrorCode.DEPENDENCY_UNAVAILABLE);code(()->service.check(true),ErrorCode.DEPENDENCY_UNAVAILABLE);actor();service.check(false);service.check(true);}
    // 验证所有入口关闭是合法能力状态，不得误判为未知。
    @Test void allFalsePublicCapabilitiesAreValidNotUnknown(){active(false,false,false);assertThat(service.capabilities()).isEqualTo(new AssistantEntryFlags(false,false,false));}
    // 验证按该业务的完整实时权限范围过滤结果并阻止越权访问。
    @Test void managementUsesFreshDatabasePermission(){actor();when(repository.mayManage(7)).thenReturn(false);code(()->service.read(),ErrorCode.ACCESS_DENIED);code(()->service.publish(0,new AssistantEntryFlags(false,false,false)),ErrorCode.ACCESS_DENIED);verify(repository,never()).active();}
    // 验证匿名用户只可访问允许的公开投影，不能执行管理操作。
    @Test void anonymousCannotManageButCanReadPublicProjection(){when(principals.current()).thenReturn(Optional.empty());when(repository.active()).thenReturn(Optional.empty());code(()->service.read(),ErrorCode.UNAUTHORIZED);code(()->service.publish(0,new AssistantEntryFlags(false,false,false)),ErrorCode.UNAUTHORIZED);assertThat(service.capabilities()).isEqualTo(new AssistantEntryFlags(true,true,true));}
    // 回归场景 publicationRetiresAndAuditsExactBooleans：验证关键调用顺序。
    @Test void publicationRetiresAndAuditsExactBooleans(){actor();active(true,true,true);when(repository.retire(1)).thenReturn(true);when(repository.nextVersion()).thenReturn(2);when(repository.insert(2,json(false,true,false),7)).thenReturn(version(2,json(false,true,false),false,"ACTIVE"));assertThat(service.publish(1,new AssistantEntryFlags(false,true,false)).flags()).isEqualTo(new AssistantEntryFlags(false,true,false));var o=inOrder(repository);o.verify(repository).retire(1);o.verify(repository).insert(2,json(false,true,false),7);o.verify(repository).audit(eq(7L),anyString(),eq(602L),eq(json(true,true,true)),eq(json(false,true,false)));}
    // 验证过期版本、状态竞争或唯一约束冲突不能被当作成功。
    @Test void staleOrRacedVersionDoesNotInsert(){actor();active(true,true,true);code(()->service.publish(0,new AssistantEntryFlags(true,true,true)),ErrorCode.STATE_CONFLICT);when(repository.retire(1)).thenReturn(false);code(()->service.publish(1,new AssistantEntryFlags(true,true,true)),ErrorCode.STATE_CONFLICT);verify(repository,never()).insert(anyInt(),anyString(),anyLong());}
    // 验证过期版本、状态竞争或唯一约束冲突不能被当作成功。
    @Test void concurrentFirstVersionConflictIs409(){actor();when(repository.active()).thenReturn(Optional.empty());when(repository.nextVersion()).thenReturn(1);when(repository.insert(anyInt(),anyString(),anyLong())).thenThrow(new DuplicateKeyException("synthetic"));code(()->service.publish(0,new AssistantEntryFlags(true,true,true)),ErrorCode.STATE_CONFLICT);verify(repository,never()).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());}
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    @Test void malformedSensitiveAndWrongTypesFailClosed(){for(String s:List.of("{}","{\"aiChat\":1,\"aiGuide\":true,\"guestAiChat\":true}","{\"aiChat\":\"false\",\"aiGuide\":true,\"guestAiChat\":true}",json(true,true,true)+" {}",json(true,true,true).replace("{","{\"aiChat\":false,"),json(true,true,true).replace("{","{\"other\":true,"))){when(repository.active()).thenReturn(Optional.of(version(1,s,false,"ACTIVE")));code(()->service.capabilities(),ErrorCode.DEPENDENCY_UNAVAILABLE);}when(repository.active()).thenReturn(Optional.of(version(1,null,true,"ACTIVE")));code(()->service.capabilities(),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    @Test void databaseFailureDoesNotBecomeDefaultsOrFalseSuccess(){when(repository.active()).thenThrow(new DataAccessResourceFailureException("synthetic"));code(()->service.capabilities(),ErrorCode.DEPENDENCY_UNAVAILABLE);code(()->service.check(false),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    @Test void invalidExpectedVersionIsRejectedBeforeDatabase(){code(()->service.publish(-1,new AssistantEntryFlags(true,true,true)),ErrorCode.VALIDATION_FAILED);code(()->service.publish(Integer.MAX_VALUE,new AssistantEntryFlags(true,true,true)),ErrorCode.VALIDATION_FAILED);verifyNoInteractions(repository);}
    // 验证只返回固定且经过校验的业务字段与本地路由，避免公开额外内部信息。
    @Test void gateAndPublicProjectionUseIndependentCurrentReads()throws Exception{for(var m:List.of(AssistantEntrySettingsService.class.getMethod("check",boolean.class),AssistantEntrySettingsService.class.getMethod("capabilities"))){var t=m.getAnnotation(Transactional.class);assertThat(t.propagation()).isEqualTo(Propagation.REQUIRES_NEW);assertThat(t.isolation()).isEqualTo(Isolation.READ_COMMITTED);}}
    // 验证返回快照中的集合不可修改，不能被调用方影响内部状态。
    @Test void administrationReturnsImmutableHistory(){actor();active(true,true,true);when(repository.history()).thenReturn(List.of(version(1,json(true,true,true),false,"ACTIVE")));assertThat(service.read().history()).hasSize(1);assertThatThrownBy(()->service.read().history().clear()).isInstanceOf(UnsupportedOperationException.class);}
    // 准备有效配置及历史记录，供返回前权限复核场景使用。
    private void prepareAuthorityRead() {
        // 构造或设置当前测试身份。
        actor();
        // 取得当前表达式确定的业务值，保存为单条查询结果供后续使用。
        var row=version(1,"{\"aiChat\":true,\"aiGuide\":true,\"guestAiChat\":true}",false,"ACTIVE");
        // 设定模拟依赖对读取当前生效的配置版本的返回值，准备当前场景所需前提。
        when(repository.active()).thenReturn(Optional.of(row));
        // 设定模拟依赖对读取按版本排列的配置历史的返回值，准备当前场景所需前提。
        when(repository.history()).thenReturn(List.of(row));
    }
    // 准备可插入新版本的状态，供发布后的权限复核场景使用。
    private void prepareAuthorityPublish() {
        // 构造或设置当前测试身份。
        actor();
        // 设定模拟依赖对读取当前生效的配置版本的返回值，准备当前场景所需前提。
        when(repository.active()).thenReturn(Optional.empty());
        // 设定模拟依赖对计算后续配置版本号的返回值，准备当前场景所需前提。
        when(repository.nextVersion()).thenReturn(1);
        // 设定模拟依赖对持久化新的配置版本并返回记录的返回值，准备当前场景所需前提。
        when(repository.insert(1,"{\"aiChat\":true,\"aiGuide\":true,\"guestAiChat\":true}",7)).thenReturn(version(1,"{\"aiChat\":true,\"aiGuide\":true,\"guestAiChat\":true}",false,"ACTIVE"));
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
        when(repository.active()).thenReturn(Optional.of(version(1,"{\"aiChat\":true,\"aiGuide\":true,\"guestAiChat\":true}",false,"ACTIVE")),Optional.of(version(2,"{\"aiChat\":true,\"aiGuide\":true,\"guestAiChat\":true}",false,"ACTIVE")));
        // 校验健康状态只使用允许的公开编码。
        code(()->service.read(),ErrorCode.STATE_CONFLICT);
    }
    // 验证审计写入后再次检查当前权限，撤权时发布不能成功。
    @Test void publicationRechecksCurrentGrantAfterTheAuditWrite() {
        // 准备可插入新版本的状态，供发布后的权限复核场景使用。
        prepareAuthorityPublish();when(repository.mayManage(7)).thenReturn(true,false);
        // 校验健康状态只使用允许的公开编码。
        code(()->service.publish(0,new AssistantEntryFlags(true,true,true)),ErrorCode.ACCESS_DENIED);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    // 验证发布末尾的数据库授权检查失败时不得报告成功。
    @Test void publicationFinalDatabaseFailureIsNotSuccessful() {
        // 准备可插入新版本的状态，供发布后的权限复核场景使用。
        prepareAuthorityPublish();when(repository.mayManage(7)).thenReturn(true).thenThrow(new DataAccessResourceFailureException("synthetic private settings diagnostic"));
        // 校验健康状态只使用允许的公开编码。
        code(()->service.publish(0,new AssistantEntryFlags(true,true,true)),ErrorCode.DEPENDENCY_UNAVAILABLE);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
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
        code(()->service.publish(0,new AssistantEntryFlags(true,true,true)),ErrorCode.ACCESS_DENIED);verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());
    }
    // 验证成功发布前必须在写审计之后再做实时授权检查。
    @Test void successfulPublicationChecksTheCurrentGrantAfterAudit() {
        // 准备可插入新版本的状态，供发布后的权限复核场景使用。
        prepareAuthorityPublish();assertThat(service.publish(0,new AssistantEntryFlags(true,true,true)).version()).isEqualTo(1);
        // 取得ordered经 verify 处理得到的业务值，保存为ordered供后续使用。
        var ordered=inOrder(repository);ordered.verify(repository).audit(eq(7L),anyString(),anyLong(),anyString(),anyString());ordered.verify(repository).mayManage(7);
    }

}
