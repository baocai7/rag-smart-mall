// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 AdminKnowledgeUploadCleanupController：限制上传清理的路径、查询与 JSON 输入，禁止客户端改写所有者或存储范围。
import com.example.smartmall.knowledge.api.AdminKnowledgeUploadCleanupController;
// 引入 OwnedKnowledgeUploadCleanupService：以当前知识管理员作为上传所有者，提供有限清理列表、详情和显式清理入口。
import com.example.smartmall.knowledge.application.OwnedKnowledgeUploadCleanupService;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 LinkedMultiValueMap：LinkedMultiValueMap 提供的类型或方法支持。
import org.springframework.util.LinkedMultiValueMap;
// 引入 *：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.*;
// 引入 ParameterizedTest：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 *：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.provider.*;
// 引入 Stream：集合、可选值及数据校验。
import java.util.stream.Stream;

// 验证KnowledgeUploadCleanupController的正常路径、边界与失败保护。
class KnowledgeUploadCleanupControllerTests {
    // 计算并保存 HASH（HASH）："a".repeat(64),BODY="{\"fingerprint\":\""+HASH+"\",\"confirmation\":\"DELETE_UNREGISTERED_UPLOAD\"}"（模拟调用参数、绑定文件身份和元数据的清理指纹、绑定操作和目标的确认文本）。
    static final String HASH="a".repeat(64),BODY="{\"fingerprint\":\""+HASH+"\",\"confirmation\":\"DELETE_UNREGISTERED_UPLOAD\"}";
    // 创建 service 的模拟依赖，用于限定外部交互和故障。
    final OwnedKnowledgeUploadCleanupService service=mock(OwnedKnowledgeUploadCleanupService.class);
    // 建立 controller（controller）：AdminKnowledgeUploadCleanupController 数据。
    final AdminKnowledgeUploadCleanupController controller=new AdminKnowledgeUploadCleanupController(service);
    // 测试 confirmedClosedRequestReturnsNoStore：敏感操作响应设置禁止缓存。
    @Test void confirmedClosedRequestReturnsNoStore(){
        // 建立 response（response）：基于确认的文件指纹执行有租约和预算保护的上传清理。
        var response=controller.cleanup("1",new LinkedMultiValueMap<>(),BODY);
        // 检查response.getStatusCode().value()（待校验值）；要求精确等于 200。
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        // 检查response.getHeaders().getCacheControl()，下方断言限定预期状态或数据。
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
        // 确认发生预期调用：基于确认的文件指纹执行有租约和预算保护的上传清理。
        verify(service).cleanup(1,HASH);
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @MethodSource("invalidBodies")
    // 测试 rejectsAmbiguousOrExtendedDestructivePayloads：非法输入或不允许的状态不会进入后续写入。
    void rejectsAmbiguousOrExtendedDestructivePayloads(String body){
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->controller.cleanup("1",new LinkedMultiValueMap<>(),body));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 测试 invalidBodies：非法输入在触及后续业务副作用前被拒绝。
    static Stream<String> invalidBodies(){
        // 返回本次业务参数的组合结果。
        return Stream.of("{}","[]",BODY+" {}",BODY.replace("}",",\"actorId\":\"7\"}"),BODY.replace("\"fingerprint\":", "\"fingerprint\":\""+HASH+"\",\"fingerprint\":"),BODY.replace("DELETE_UNREGISTERED_UPLOAD","DELETE"),BODY.replace("\"DELETE_UNREGISTERED_UPLOAD\"","true"),BODY.replace("\""+HASH+"\"","null"),BODY.replace(HASH,"b".repeat(63)),BODY.replace(HASH,"A".repeat(64)));
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"0","01","+1","-1","9223372036854775808","18446744073709551615"})
    // 测试 rejectsNoncanonicalOrOverflowIds：非法输入或不允许的状态不会进入后续写入。
    void rejectsNoncanonicalOrOverflowIds(String id){
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->controller.detail(id,new LinkedMultiValueMap<>()));
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->controller.cleanup(id,new LinkedMultiValueMap<>(),BODY));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 验证清理请求不能让客户端传入桶或上传所有者覆盖服务端范围。
    @Test void noClientBucketOrOwnerOverrides(){
        // 建立 query（查询条件）：LinkedMultiValueMap 数据。
        var query=new LinkedMultiValueMap<String,String>();
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        query.add("bucket","synthetic");
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->controller.detail("1",query));
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->controller.cleanup("1",query,BODY));
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->controller.list(query));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 测试 boundedKeysetQueryRejectsDuplicateLimit：查询或后台处理数量始终有界。
    @Test void boundedKeysetQueryRejectsDuplicateLimit(){
        // 建立 query（查询条件）：LinkedMultiValueMap 数据。
        var query=new LinkedMultiValueMap<String,String>();
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        query.add("limit","10");
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        query.add("limit","20");
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->controller.list(query));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"0","21","invalid"})
    // 验证清理列表使用有限分页大小并拒绝超限。
    void boundsListPage(String limit){
        // 建立 query（查询条件）：LinkedMultiValueMap 数据。
        var query=new LinkedMultiValueMap<String,String>();
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        query.add("limit",limit);
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->controller.list(query));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 构造输入字段或业务规则校验失败的错误。
    void invalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable action){
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(action).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
