// 声明 com.example.smartmall.bootstrap 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.bootstrap;

// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.*;
// 引入 KnowledgeRetrievalConfiguration，用于项目内模块类型。
import com.example.smartmall.bootstrap.config.KnowledgeRetrievalConfiguration;
// 引入 KnowledgeRetrievalSettings，用于项目内模块类型。
import com.example.smartmall.shared.model.KnowledgeRetrievalSettings;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 ApplicationContextRunner，用于Spring 框架组件与集成接口。
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

// 验证 KnowledgeRetrievalDefaults 的实现、边界和失败处理；下方用例给出具体场景。
class KnowledgeRetrievalDefaultsTests {
    // 初始化应用上下文（ApplicationContextRunner），保存当前对象需要的状态。
    final ApplicationContextRunner context=new ApplicationContextRunner().withUserConfiguration(KnowledgeRetrievalConfiguration.class);
    // 标记一个由 JUnit 执行的测试场景。
    @Test void defaultsMatchTheExistingReferencePolicy(){context.run(c->assertThat(c.getBean(KnowledgeRetrievalSettings.class)).isEqualTo(KnowledgeRetrievalSettings.defaults()));}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void explicitPolicySupportsThresholdEndpointsAndIndependentRouteBounds(){for(String threshold:new String[]{"0","1"})context.withPropertyValues("smart-mall.rag.knowledge-retrieval.similarity-threshold="+threshold,"smart-mall.rag.knowledge-retrieval.bm25-top-k=1","smart-mall.rag.knowledge-retrieval.knn-top-k=9").run(c->assertThat(c.getBean(KnowledgeRetrievalSettings.class).bm25TopK()).isEqualTo(1));}
    // 标记一个由 JUnit 执行的测试场景。
    @Test void invalidDeploymentPolicyPreventsStartup(){for(String property:new String[]{"similarity-threshold=-0.1","similarity-threshold=1.1","similarity-threshold=0.1234567","bm25-top-k=0","knn-top-k=11","bm25-top-k=1.5"})context.withPropertyValues("smart-mall.rag.knowledge-retrieval."+property).run(c->assertThat(c).hasFailed());}
}
