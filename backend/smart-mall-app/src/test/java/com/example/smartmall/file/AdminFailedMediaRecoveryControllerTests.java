// 文件管理模块：模块边界。
package com.example.smartmall.file;
// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 AdminFailedMediaRecoveryController：只接受单一 confirmed=true JSON 请求，对当前所有者失败媒体执行恢复清理。
import com.example.smartmall.file.api.AdminFailedMediaRecoveryController;
// 引入 *：文件模块业务服务与内部结果类型。
import com.example.smartmall.file.application.*;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 LinkedMultiValueMap：LinkedMultiValueMap 提供的类型或方法支持。
import org.springframework.util.LinkedMultiValueMap;
// 验证AdminFailedMediaRecoveryController的正常路径、边界与失败保护。
class AdminFailedMediaRecoveryControllerTests {
    // 创建 service 的模拟依赖，用于限定外部交互和故障。
    final OwnedFailedMediaRecoveryService service=mock(OwnedFailedMediaRecoveryService.class);
    // 建立 controller（controller）：AdminFailedMediaRecoveryController 数据。
    final AdminFailedMediaRecoveryController controller=new AdminFailedMediaRecoveryController(service);
    // 验证恢复接口只接受单字段布尔 confirmed=true，不接受其他类型或扩展字段。
    @Test void onlyLiteralTrueSingleFieldJsonIsAccepted(){
        // 逐项处理String 数据，当前项为 body（原始 JSON 请求体）。
        for(String body:new String[]{"{}","[]","null","{\"confirmed\":false}","{\"confirmed\":\"true\"}","{\"confirmed\":1}","{\"confirmed\":true,\"creatorId\":9}","{\"confirmed\":true,\"confirmed\":true}","{\"confirmed\":true} {}","x"})assertThatThrownBy(()->controller.recover("1",new LinkedMultiValueMap<>(),body)).isInstanceOf(ApiException.class);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 测试 nonCanonicalOrOutOfRangeIdsAreRejected：不满足约束的输入或状态被拒绝。
    @Test void nonCanonicalOrOutOfRangeIdsAreRejected(){
        // 逐项处理String 数据，当前项为 id（记录标识）。
        for(String id:new String[]{"0","-1","01","+1","9223372036854775808","1.0"})assertThatThrownBy(()->controller.recover(id,new LinkedMultiValueMap<>(),"{\"confirmed\":true}")).isInstanceOf(ApiException.class);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 验证恢复接口不能从查询参数接受调用者或桶范围。
    @Test void callerScopeCannotBePassedInQuery(){
        // 建立 query（查询条件）：LinkedMultiValueMap 数据。
        var query=new LinkedMultiValueMap<String,String>();
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        query.add("creatorId","7");
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->controller.recover("1",query,"{\"confirmed\":true}")).isInstanceOf(ApiException.class);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 验证恢复回执不含桶与对象路径，并设置禁止缓存。
    @Test void receiptHasNoStorageIdentityAndIsNotCached(){
        // 模拟 核对当前所有者、显式确认及失败文件状态后恢复清理；本场景返回 FailedProductMediaRecoveryService.Result.DELETED。
        when(service.recover(1,true)).thenReturn(FailedProductMediaRecoveryService.Result.DELETED);
        // 建立 response（response）：核对当前所有者、显式确认及失败文件状态后恢复清理。
        var response=controller.recover("1",new LinkedMultiValueMap<>(),"{\"confirmed\":true}");
        // 检查response.getHeaders().getCacheControl()，下方断言限定预期状态或数据。
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
        // 检查response.getBody().data()；要求精确等于 Receipt 数据。
        assertThat(response.getBody().data()).isEqualTo(new AdminFailedMediaRecoveryController.Receipt("1","DELETED"));
        // 确认发生预期调用：核对当前所有者、显式确认及失败文件状态后恢复清理。
        verify(service).recover(1,true);
    }
}
