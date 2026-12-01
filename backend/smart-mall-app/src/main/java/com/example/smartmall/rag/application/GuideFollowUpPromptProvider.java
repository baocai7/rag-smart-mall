// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 显式表达不存在的模板或归属信息。
import java.util.Optional;

// 提供已启用的导购追问模板，隔离模板持久化细节。
public interface GuideFollowUpPromptProvider {
    // 用于读取已启用导购模板的固定编码。
    String TEMPLATE_CODE="GUIDE_FOLLOW_UP";
    // 读取当前已启用的固定追问主题模板，缺省由调用方明确降级。
    Optional<GuideSlotPromptProvider.Prompt> active();
}
