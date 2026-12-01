// 声明 com.example.smartmall.test 包，归属测试辅助对象。
package com.example.smartmall.test;

// 引入 *，用于集合、空值包装或通用工具。
import java.util.*;

/** Explicit confirmation payloads for existing synthetic knowledge action journeys. */
// 构造知识版本操作请求的测试载荷，统一版本号及并发控制令牌表示。
public final class KnowledgeActionPayloads {
    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private KnowledgeActionPayloads(){}
    // 组装知识版本操作的测试请求载荷，包含操作及并发版本信息。
    public static Map<String,Object> body(long versionId,String action,int sourceVersion){return body(Long.toString(versionId),action,sourceVersion);}
    // 组装知识版本操作的测试请求载荷，包含操作及并发版本信息。
    public static Map<String,Object> body(String versionId,String action,int sourceVersion){
        // 创建结果（var），初始化参数见当前表达式。
        var result=new LinkedHashMap<String,Object>();result.put("expectedSourceVersion",sourceVersion);
        // 向结果写入键 "confirmation"，对应值来自 action.toUpperCase(Locale.ROOT)+"_KNOWLEDGE_VERSION:"+versionId+":"+source…。
        result.put("confirmation",action.toUpperCase(Locale.ROOT)+"_KNOWLEDGE_VERSION:"+versionId+":"+sourceVersion);
        // 根据 `action.equals("rollback")` 决定是否执行此分支。
        if(action.equals("rollback"))result.put("reason","Synthetic verified rollback");return result;
    }
}
