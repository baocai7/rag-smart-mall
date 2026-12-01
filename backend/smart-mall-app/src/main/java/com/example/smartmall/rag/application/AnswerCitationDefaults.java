// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入统一策略配置，在检索、引用或限流边界复用参数校验。
import com.example.smartmall.shared.model.AnswerCitationLimit;
// 将外部配置绑定到经过校验的配置对象。
import org.springframework.boot.context.properties.ConfigurationProperties;
// 声明配置缺省时采用的受限默认值。
import org.springframework.boot.context.properties.bind.DefaultValue;

// 绑定该命名空间的外部配置，并由构造器校验允许范围。
@ConfigurationProperties("smart-mall.rag.answer-citations")
// 绑定单次回答引用数量的默认配置，并复用领域对象校验上限。
public record AnswerCitationDefaults(@DefaultValue("5") int maxCitations) {
    // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
    public AnswerCitationDefaults {new AnswerCitationLimit(maxCitations);}
    // 把引用数量配置转换为经过校验的领域上限。
    public AnswerCitationLimit limit(){return new AnswerCitationLimit(maxCitations);}
}
