// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 KnowledgeVersionActionConsent：把用户确认严格绑定到版本、知识源乐观锁版本和具体操作；回滚还需有效原因及可审计摘要。
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent;
// 引入 Operation：Operation 提供的类型或方法支持。
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent.Operation;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 JsonParser：严格 JSON 解析与请求字段校验。
import com.fasterxml.jackson.core.JsonParser;
// 引入 *：严格 JSON 解析与请求字段校验。
import com.fasterxml.jackson.databind.*;
// 引入 IOException：文件内容流式读写与 IO 异常。
import java.io.IOException;
// 引入 *：集合、可选值及数据校验。
import java.util.*;

// 严格校验操作请求 JSON 的字段集合、类型、目标标识和显式确认内容。
final class KnowledgeVersionActionInputs {
    // 严格 JSON 读取器，拒绝重复键及根节点之后的多余内容。
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class).with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    // 构造KnowledgeVersionActionInputs，保存依赖或校验数据快照，供后续业务处理使用。
    private KnowledgeVersionActionInputs(){
    }
    // 校验请求或文件内容并转换为业务可用的数据结构。
    static KnowledgeVersionActionConsent parse(String id,String body,Operation operation){
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try{
            // 条件 id==null||!id.matches("[1-9][0-9] 决定当前分支；条件触发则输入字段或业务规则校验失败的错误。
            if(id==null||!id.matches("[1-9][0-9]{0,18}")||body==null||body.length()>8192)throw invalid();
            // 计算并保存 versionId（知识版本标识）：Long.parseLong(id)（记录标识）。
            long versionId=Long.parseLong(id);
            // 计算并保存 value（待校验值）：JSON.readTree(body)（启用严格解析的 JSON 读取器、原始 JSON 请求体）。
            JsonNode value=JSON.readTree(body);
            // 计算并保存 fields（fields）：本次业务参数的组合结果。
            Set<String> fields=operation==Operation.ROLLBACK?Set.of("expectedSourceVersion","confirmation","reason"):Set.of("expectedSourceVersion","confirmation");
            // 根据待校验值判断是否进入本分支（value==null||!value.isObject()||value.size()!=fields.size()）；条件触发则输入字段或业务规则校验失败的错误。
            if(value==null||!value.isObject()||value.size()!=fields.size())throw invalid();
            // 建立 actual（actual）：用于唯一性检查的集合。
            var actual=new HashSet<String>();
            // 使用 待校验值 的 fieldNames 处理当前参数，结果用于本段校验请求或文件内容并转换为业务可用的数据结构。
            value.fieldNames().forEachRemaining(actual::add);
            // 条件 !actual.equals(fields) 决定当前分支；条件触发则输入字段或业务规则校验失败的错误。
            if(!actual.equals(fields))throw invalid();
            // 计算并保存 number（解析后的整数）：待校验值中的本地文件路径。
            var number=value.path("expectedSourceVersion");
            // 根据绑定操作和目标的确认文本判断是否进入本分支（!number.isIntegralNumber()||!number.canConvertToInt()||!value.path("confirmation").isTextual()）；条件触发则输入字段或业务规则校验失败的错误。
            if(!number.isIntegralNumber()||!number.canConvertToInt()||!value.path("confirmation").isTextual())throw invalid();
            // 根据明确确认的版本操作判断是否进入本分支（operation==Operation.ROLLBACK&&!value.path("reason").isTextual()）；条件触发则输入字段或业务规则校验失败的错误。
            if(operation==Operation.ROLLBACK&&!value.path("reason").isTextual())throw invalid();
            // 返回KnowledgeVersionActionConsent 数据。
            return new KnowledgeVersionActionConsent(versionId,number.intValue(),operation,value.path("confirmation").textValue(),operation==Operation.ROLLBACK?value.path("reason").textValue():null);
        }
        // 捕获流读取或临时文件 IO 失败，转换业务错误或记录清理日志。
        catch(IOException|NumberFormatException failure){
            // 输入字段或业务规则校验失败的错误。
            throw invalid();
        }
    }
    // 构造输入字段或业务规则校验失败的错误。
    private static ApiException invalid(){
        // 参数格式或边界不符合接口约定。
        return new ApiException(ErrorCode.VALIDATION_FAILED,"Use canonical IDs and the exact documented action confirmation payload.");
    }
}
