// 声明KnowledgeRetrieval所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 *：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.*;
// 引入 AdminKnowledgeRetrievalSettingsController：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.api.AdminKnowledgeRetrievalSettingsController;
// 引入 KnowledgeRetrievalSettingsService：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.application.KnowledgeRetrievalSettingsService;
// 引入 KnowledgeRetrievalSettings：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.KnowledgeRetrievalSettings;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 LinkedMultiValueMap，用于本文件的类型声明与实现依赖。
import org.springframework.util.LinkedMultiValueMap;

// 覆盖KnowledgeRetrieval的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AdminKnowledgeRetrievalSettingsControllerTests {
    // 创建知识检索阈值与召回数量配置应用服务的模拟对象，用于隔离依赖并控制测试输入。
    final KnowledgeRetrievalSettingsService service=mock(KnowledgeRetrievalSettingsService.class);
    // 取得知识检索阈值与召回数量配置对象，保存为controller供后续使用。
    final AdminKnowledgeRetrievalSettingsController controller=new AdminKnowledgeRetrievalSettingsController(service);
    // 取得LinkedMultiValueMap对象，保存为empty供后续使用。
    final LinkedMultiValueMap<String,String> empty=new LinkedMultiValueMap<>();
    // 验证精确确认语和合法整数配置通过，响应禁止缓存。
    @Test void exactConfirmedBodyAcceptsTenAndDisablesCaching(){
        // 取得controller经 publish 处理得到的业务值，保存为本次处理结果供后续使用。
        var result=controller.publish(empty,"{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":10,\"knnTopK\":10}");
        // 断言结果包含约定成员，并按链式条件核对顺序、字段或内容。
        verify(service).publish(0,new KnowledgeRetrievalSettings(new java.math.BigDecimal("0.72"),10,10));assertThat(result.getHeaders().getCacheControl()).contains("no-store");
    }
    // 验证损坏、重复、额外字段、尾随 JSON 或类型错误在接口层被拒绝。
    @Test void malformedDuplicateExtraTrailingAndWrongTypesNeverReachService(){
        // 逐项处理当前集合中的元素，使每条记录遵循相同业务规则。
        for(String body:List.of("null","[]","{}","{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":1,\"knnTopK\":10} {}",
                // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                "{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":1,\"bm25TopK\":2,\"knnTopK\":10}",
                // 传入约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "{\"similarityThreshold\":0.72,\"confirmed\":false,\"expectedVersion\":0,\"bm25TopK\":1,\"knnTopK\":10}","{\"similarityThreshold\":0.72,\"confirmed\":\"true\",\"expectedVersion\":0,\"bm25TopK\":1,\"knnTopK\":10}",
                // 传入约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0.0,\"bm25TopK\":1,\"knnTopK\":10}","{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":1.0,\"knnTopK\":10}",
                // 传入约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":\"1\",\"knnTopK\":10}","{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":0,\"knnTopK\":10}",
                // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
                "{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":11,\"knnTopK\":10}","{\"similarityThreshold\":0.72,\"confirmed\":true,\"expectedVersion\":0,\"bm25TopK\":1,\"key\":\"other\",\"knnTopK\":10}"," ".repeat(1025)))
            // 执行预期失败的测试操作，并在后续断言中核对异常类型或错误码。
            assertThatThrownBy(()->controller.publish(empty,body)).isInstanceOf(ApiException.class);
        // 确认本场景下不应发生的依赖调用或写入没有发生。
        verifyNoInteractions(service);
    }
    // 验证配置接口拒绝附加查询参数，避免出现未定义作用域。
    @Test void queryScopesAreNeverAccepted(){var query=new LinkedMultiValueMap<String,String>();query.add("key","other");assertThatThrownBy(()->controller.read(query)).isInstanceOf(ApiException.class);assertThatThrownBy(()->controller.publish(query,"{}")).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
    // 验证读取响应禁止缓存，接口要求配置管理权限。
    @Test void readIsNoStoreAndRequiresConfigManage(){assertThat(controller.read(empty).getHeaders().getCacheControl()).contains("no-store");verify(service).read();assertThat(AdminKnowledgeRetrievalSettingsController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('config:manage')");}
    // 验证相似度阈值在转换为二进制浮点数之前按十进制精度验证。
    @Test void thresholdPrecisionIsValidatedBeforeAnyBinaryFloatRounding(){for(String value:List.of("-0.1","1.1","0.72000000000000001","1e-1000","\"0.72\"","null"))assertThatThrownBy(()->controller.publish(empty,"{\"confirmed\":true,\"expectedVersion\":0,\"similarityThreshold\":"+value+",\"bm25TopK\":10,\"knnTopK\":10}")).isInstanceOf(ApiException.class);verifyNoInteractions(service);}
}
