// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import org.springframework.scheduling.annotation.Scheduled;
// 将组件注册到 Spring 容器以便依赖注入。
import org.springframework.stereotype.Component;

// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Component
// 仅在恢复开关启用时注册扫描任务，未配置时默认启用。
@ConditionalOnProperty(prefix = "smart-mall.rag.recovery", name = "enabled", havingValue = "true",
        matchIfMissing = true)
// 按配置定时触发遗留流恢复扫描。
public class RagStreamRecoveryJob {

    // 保存遗留流恢复服务。
    private final RagStreamRecoveryService recovery;

    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public RagStreamRecoveryJob(RagStreamRecoveryService recovery) {
        // 装配遗留流恢复服务。
        this.recovery = recovery;
    }

    // 按配置的首次延迟与扫描间隔执行恢复任务。
    @Scheduled(initialDelayString = "${smart-mall.rag.recovery.initial-delay-ms:30000}",
            fixedDelayString = "${smart-mall.rag.recovery.scan-interval-ms:30000}")
    // 触发一次有界遗留流恢复扫描。
    public void recover() {
        // 扫描并终结本批遗留的未完成助手消息。
        recovery.recoverBatch();
    }
}
