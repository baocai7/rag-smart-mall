// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 AdminKnowledgeVersionActionController：提供带严格明确确认内容的知识版本发布、回滚与停用入口。
import com.example.smartmall.knowledge.api.AdminKnowledgeVersionActionController;
// 引入 KnowledgeVersionPublicationService：核实显式确认、当前发布权限、源版本及 ES 片段快照，再原子发布、回滚或停用知识版本。
import com.example.smartmall.knowledge.application.KnowledgeVersionPublicationService;
// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.security.*;
// 引入 KnowledgeActionPayloads：KnowledgeActionPayloads 提供的类型或方法支持。
import com.example.smartmall.test.KnowledgeActionPayloads;
// 引入 ObjectMapper：严格 JSON 解析与请求字段校验。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 *：集合、可选值及数据校验。
import java.util.*;
// 引入 Stream：集合、可选值及数据校验。
import java.util.stream.Stream;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 ParameterizedTest：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 *：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.provider.*;
// 引入 *：* 提供的类型或方法支持。
import org.springframework.util.*;

// 验证KnowledgeVersionActionController的正常路径、边界与失败保护。
class KnowledgeVersionActionControllerTests {
    // 创建 service 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeVersionPublicationService service=mock(KnowledgeVersionPublicationService.class);
    // 创建 principals 的模拟依赖，用于限定外部交互和故障。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 建立 actor（当前操作身份）：CurrentPrincipal 数据。
    final CurrentPrincipal actor=new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("knowledge:manage"));
    // 建立 controller（controller）：AdminKnowledgeVersionActionController 数据。
    final AdminKnowledgeVersionActionController controller=new AdminKnowledgeVersionActionController(service,principals);
    // 严格 JSON 读取器，拒绝重复键及根节点之后的多余内容。
    static final ObjectMapper JSON=new ObjectMapper();
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"publish","rollback","disable"})
    // 测试 closedPayloadReachesServiceWithBoundConsentAndNoStore：敏感操作响应设置禁止缓存。
    void closedPayloadReachesServiceWithBoundConsentAndNoStore(String action)throws Exception {
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.of(actor)（当前操作身份）。
        when(principals.current()).thenReturn(Optional.of(actor));
        // 计算并保存 payload（payload）：KnowledgeActionPayloads中的原始 JSON 请求体。
        var payload=KnowledgeActionPayloads.body("2",action,4);
        // 根据是否执行回滚发布判断是否进入本分支（action.equals("rollback"))payload.put("reason","  Synthetic rollback reason  ");）。
        if(action.equals("rollback"))payload.put("reason","  Synthetic rollback reason  ");
        // 建立 consent（用户对目标、操作及源版本的明确确认）：KnowledgeVersionActionConsent 数据。
        var consent=new KnowledgeVersionActionConsent(2,4,KnowledgeVersionActionConsent.Operation.valueOf(action.toUpperCase(Locale.ROOT)),payload.get("confirmation").toString(),action.equals("rollback")?"Synthetic rollback reason":null);
        // 建立 result（本次处理结果）：版本变更后的生效状态、知识源新乐观锁版本及被替换版本。
        var result=new KnowledgeVersionActionResult(2,3,action.equals("disable")?"DISABLED":"ACTIVE",5,null);
        // 根据用户对目标、操作及源版本的明确确认判断是否进入本分支（action.equals("disable"))when(service.disable(2,4,actor,consent)).thenReturn(result);）。
        if(action.equals("disable"))when(service.disable(2,4,actor,consent)).thenReturn(result);
        // 模拟 核实确认、当前权限和 ES 内容后提交发布或回滚；本场景返回 本次处理结果。
        else when(service.publish(2,4,actor,action.equals("rollback"),consent)).thenReturn(result);
        // 建立 response（response）：call(action,"2",new LinkedMultiValueMap<>(),JSON.writeValueAsString(payload))（待断言业务调用、业务或审计操作、启用严格解析的 JSON 读取器）。
        var response=call(action,"2",new LinkedMultiValueMap<>(),JSON.writeValueAsString(payload));
        // 检查response.getHeaders().getCacheControl()；要求精确等于 "no-store"。
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        // 检查response.getBody().data().versionId()（知识版本标识）；要求精确等于 "2"。
        assertThat(response.getBody().data().versionId()).isEqualTo("2");
        // 根据用户对目标、操作及源版本的明确确认判断是否进入本分支（action.equals("disable"))verify(service).disable(2,4,actor,consent);）。
        if(action.equals("disable"))verify(service).disable(2,4,actor,consent);
        // 确认发生预期调用：核实确认、当前权限和 ES 内容后提交发布或回滚。
        else verify(service).publish(2,4,actor,action.equals("rollback"),consent);
    }
    // 测试 invalidBodies：非法输入在触及后续业务副作用前被拒绝。
    static Stream<Arguments> invalidBodies(){
        // 建立 rows（数据库查询结果）：可变结果列表。
        var rows=new ArrayList<Arguments>();
        // 逐项处理固定样本或只读集合，当前项为 action（业务或审计操作）。
        for(String action:List.of("publish","rollback","disable")){
            // 计算并保存 confirm（confirm）：action.toUpperCase(Locale.ROOT)+"_KNOWLEDGE_VERSION:2:4"（业务或审计操作）。
            String confirm=action.toUpperCase(Locale.ROOT)+"_KNOWLEDGE_VERSION:2:4";
            // 计算并保存 tail（tail）：action.equals("rollback")?",\"reason\":\"Synthetic reason\"":""（业务或审计操作、是否执行回滚发布、回滚原因）。
            String tail=action.equals("rollback")?",\"reason\":\"Synthetic reason\"":"";
            // 逐项处理固定样本或只读集合，当前项为 token（本次清理租约的唯一凭据）。
            for(String token:List.of("null","\"4\"","4.0","-1","2147483647","true"))rows.add(Arguments.of(action,"{\"expectedSourceVersion\":"+token+",\"confirmation\":\""+confirm+"\""+tail+"}"));
            // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
            rows.add(Arguments.of(action,"{\"expectedSourceVersion\":4}"));
            // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
            rows.add(Arguments.of(action,"{\"expectedSourceVersion\":4,\"confirmation\":\"wrong\""+tail+"}"));
            // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
            rows.add(Arguments.of(action,"{\"expectedSourceVersion\":4,\"expectedSourceVersion\":4,\"confirmation\":\""+confirm+"\""+tail+"}"));
            // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
            rows.add(Arguments.of(action,"{\"expectedSourceVersion\":4,\"confirmation\":\""+confirm+"\""+tail+",\"actor\":7}"));
            // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
            rows.add(Arguments.of(action,"{\"expectedSourceVersion\":4,\"confirmation\":\""+confirm+"\""+tail+"} {}"));
        }
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        rows.add(Arguments.of("rollback","{\"expectedSourceVersion\":4,\"confirmation\":\"ROLLBACK_KNOWLEDGE_VERSION:2:4\",\"reason\":null}"));
        // 返回rows.stream()（数据库查询结果）。
        return rows.stream();
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest(name="invalid-contract[{index}]") @MethodSource("invalidBodies")
    // 测试 invalidInputStopsBeforeService：非法输入在触及后续业务副作用前被拒绝。
    void invalidInputStopsBeforeService(String action,String body){
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->call(action,"2",new LinkedMultiValueMap<>(),body));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"0","-1","01","+2","9223372036854775808","18446744073709551615"})
    // 测试 noncanonicalTargetIsRejected：不满足约束的输入或状态被拒绝。
    void noncanonicalTargetIsRejected(String id)throws Exception {
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->call("publish",id,new LinkedMultiValueMap<>(),JSON.writeValueAsString(KnowledgeActionPayloads.body("2","publish",4))));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"publish","rollback","disable"})
    // 验证额外查询参数不能覆盖已经明确确认的版本操作目标。
    void queryCannotOverrideConfirmedTarget(String action)throws Exception {
        // 建立 query（查询条件）：LinkedMultiValueMap 数据。
        var query=new LinkedMultiValueMap<String,String>();
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        query.add("reason","override");
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->call(action,"2",query,JSON.writeValueAsString(KnowledgeActionPayloads.body("2",action,4))));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 按场景参数发起对应 HTTP 请求。
    org.springframework.http.ResponseEntity<com.example.smartmall.shared.api.ApiResponse<com.example.smartmall.knowledge.api.KnowledgeVersionActionResponse>> call(String action,String id,MultiValueMap<String,String> query,String body){
        // 返回switch(action){（业务或审计操作）。
        return switch(action){
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "publish"->controller.publish(id,query,body);
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "rollback"->controller.rollback(id,query,body);
            // 核实显式确认、当前权限及乐观锁后停用生效版本。
            default->controller.disable(id,query,body);
        }
        ;
    }
    // 构造输入字段或业务规则校验失败的错误。
    void invalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable work){
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(work).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
