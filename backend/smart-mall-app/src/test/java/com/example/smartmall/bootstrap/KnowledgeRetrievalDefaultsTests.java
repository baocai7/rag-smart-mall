package com.example.smartmall.bootstrap;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.bootstrap.config.KnowledgeRetrievalConfiguration;
import com.example.smartmall.shared.model.KnowledgeRetrievalSettings;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class KnowledgeRetrievalDefaultsTests {
    final ApplicationContextRunner context=new ApplicationContextRunner().withUserConfiguration(KnowledgeRetrievalConfiguration.class);
    @Test void defaultsMatchTheExistingReferencePolicy(){context.run(c->assertThat(c.getBean(KnowledgeRetrievalSettings.class)).isEqualTo(KnowledgeRetrievalSettings.defaults()));}
    @Test void explicitPolicySupportsThresholdEndpointsAndIndependentRouteBounds(){for(String threshold:new String[]{"0","1"})context.withPropertyValues("smart-mall.rag.knowledge-retrieval.similarity-threshold="+threshold,"smart-mall.rag.knowledge-retrieval.bm25-top-k=1","smart-mall.rag.knowledge-retrieval.knn-top-k=9").run(c->assertThat(c.getBean(KnowledgeRetrievalSettings.class).bm25TopK()).isEqualTo(1));}
    @Test void invalidDeploymentPolicyPreventsStartup(){for(String property:new String[]{"similarity-threshold=-0.1","similarity-threshold=1.1","similarity-threshold=0.1234567","bm25-top-k=0","knn-top-k=11","bm25-top-k=1.5"})context.withPropertyValues("smart-mall.rag.knowledge-retrieval."+property).run(c->assertThat(c).hasFailed());}
}
