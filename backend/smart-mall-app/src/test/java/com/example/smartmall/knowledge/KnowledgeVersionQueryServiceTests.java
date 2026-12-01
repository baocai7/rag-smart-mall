// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.*;
// 引入 *：知识模块业务服务与内部结果类型。
import com.example.smartmall.knowledge.application.*;
// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 *：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.*;
// 引入 ParameterizedTest：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 ValueSource：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.provider.ValueSource;
// 引入 *：集合、可选值及数据校验。
import java.util.*;

// 验证校验知识源、版本状态及分页边界，查询版本列表后再次核验当前权限的正常路径、边界与失败保护。
class KnowledgeVersionQueryServiceTests {
    // 创建 repository 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeVersionRepository repository=mock(KnowledgeVersionRepository.class);
    // 创建 authorization 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeManagementAuthorization authorization=mock(KnowledgeManagementAuthorization.class);
    // 建立 service（当前接口依赖的业务服务）：KnowledgeVersionQueryService 数据。
    final KnowledgeVersionQueryService service=new KnowledgeVersionQueryService(repository,authorization);
    // 测试 normalizesStatusAndKeepsBoundedDefaults：查询或后台处理数量始终有界。
    @Test void normalizesStatusAndKeepsBoundedDefaults(){
        // 模拟 根据业务可见性与可选条件查询总数和一页数据；本场景返回 固定样本或只读集合。
        when(repository.findPage(any())).thenReturn(new KnowledgeVersionPage(List.of(),0,1,20));
        // 按已校验的范围和分页边界返回业务列表。
        service.list("12"," failed ",null,null);
        // 确认发生预期调用：根据业务可见性与可选条件查询总数和一页数据。
        verify(repository).findPage(new KnowledgeVersionQuery(12,"FAILED",1,20));
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"0","-1","9223372036854775808","18446744073709551615"})
    // 测试 rejectsUnsupportedSourceId：非法输入或不允许的状态不会进入后续写入。
    void rejectsUnsupportedSourceId(String id){
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list(id,null,null,null)).isInstanceOf(ApiException.class);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(repository,authorization);
    }
    // 测试 currentAuthorityRequiredBeforeLookup：当前有效授权必须优先于旧身份快照。
    @Test void currentAuthorityRequiredBeforeLookup(){
        // 模拟 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；本场景注入依赖失败。
        when(authorization.requireManager()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list("12",null,null,null)).isInstanceOf(ApiException.class);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(repository);
    }
    // 测试 dependencyFailureIsSanitized：故障保持明确错误与可恢复状态。
    @Test void dependencyFailureIsSanitized(){
        // 模拟 根据业务可见性与可选条件查询总数和一页数据；本场景注入依赖失败。
        when(repository.findPage(any())).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list("12",null,null,null)).isInstanceOf(ApiException.class).hasMessageNotContaining("private SQL");
    }
    // 测试 invalidStatusIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidStatusIsRejectedBeforeAuthorization(){
        // 构造输入字段或业务规则校验失败的错误。
        invalid("12","UNKNOWN",null,null);
    }
    // 测试 invalidPageIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidPageIsRejectedBeforeAuthorization(){
        // 构造输入字段或业务规则校验失败的错误。
        invalid("12",null,"0",null);
    }
    // 测试 invalidSizeIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidSizeIsRejectedBeforeAuthorization(){
        // 构造输入字段或业务规则校验失败的错误。
        invalid("12",null,null,"101");
    }
    // 测试 missingSourceIdIsRejectedBeforeAuthorization：不满足约束的输入或状态被拒绝。
    @Test void missingSourceIdIsRejectedBeforeAuthorization(){
        // 构造输入字段或业务规则校验失败的错误。
        invalid(null,null,null,null);
    }
    // 测试 blankSourceIdIsRejectedBeforeAuthorization：不满足约束的输入或状态被拒绝。
    @Test void blankSourceIdIsRejectedBeforeAuthorization(){
        // 构造输入字段或业务规则校验失败的错误。
        invalid(" ",null,null,null);
    }
    // 测试 listThenCurrentGrantRevocationWithholdsPage：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void listThenCurrentGrantRevocationWithholdsPage(){
        // 建立 actor（当前操作身份）：Manager 数据。
        var actor=new KnowledgeManagementAuthorization.Manager(7,"PLATFORM_ADMIN");
        // 模拟 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；本场景返回 当前操作身份。
        when(authorization.requireManager()).thenReturn(actor);
        // 模拟 根据业务可见性与可选条件查询总数和一页数据。
        when(repository.findPage(any())).thenAnswer(i->{
            // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景注入依赖失败。
            when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
            // 返回固定样本或只读集合。
            return new KnowledgeVersionPage(List.of(),0,1,20);
        }
        );
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->service.list("12",null,null,null)).isInstanceOfSatisfying(ApiException.class,
                // 传入e的稳定业务错误码，供当前对象映射或边界校验使用。
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    // 测试 listThenIdentityChangeWithholdsPage：身份改变时不得继续原用户操作。
    @Test void listThenIdentityChangeWithholdsPage(){
        // 建立 actor（当前操作身份）：Manager 数据。
        var actor=new KnowledgeManagementAuthorization.Manager(7,"PLATFORM_ADMIN");
        // 模拟 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；本场景返回 当前操作身份。
        when(authorization.requireManager()).thenReturn(actor);
        // 模拟 根据业务可见性与可选条件查询总数和一页数据。
        when(repository.findPage(any())).thenAnswer(i->{
            // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景注入依赖失败。
            when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
            // 返回固定样本或只读集合。
            return new KnowledgeVersionPage(List.of(),1,1,20);
        }
        );
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->service.list("12",null,null,null)).isInstanceOfSatisfying(ApiException.class,
                // 传入e的稳定业务错误码，供当前对象映射或边界校验使用。
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    // 构造输入字段或业务规则校验失败的错误。
    private void invalid(String sourceId,String status,String page,String size){
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->service.list(sourceId,status,page,size)).isInstanceOfSatisfying(ApiException.class,
                // 传入e的稳定业务错误码，供当前对象映射或边界校验使用。
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(repository,authorization);
    }
}
