// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 StandardCharsets：本地临时文件、字符编码及字节处理。
import java.nio.charset.StandardCharsets;
// 引入 *：内容 SHA-256 摘要计算。
import java.security.*;
// 引入 HexFormat：集合、可选值及数据校验。
import java.util.HexFormat;

/** Binds explicit action confirmation to its target and optimistic source version. */
// 把用户确认严格绑定到版本、知识源乐观锁版本和具体操作；回滚还需有效原因及可审计摘要。
public record KnowledgeVersionActionConsent(long versionId,int expectedSourceVersion,Operation operation,String confirmation,String reason) {
    // 可显式确认的发布、回滚和停用操作。
    public enum Operation {
        // 只允许发布、回滚和停用三种明确确认操作。
        PUBLISH,ROLLBACK,DISABLE;
        // 生成精确绑定操作、版本和源版本的确认文本。
        public String text(long id,int sourceVersion){
            // 返回name()+"_KNOWLEDGE_VERSION:"+id+":"+sourceVersion（待校验名称、记录标识、知识源乐观锁版本）。
            return name()+"_KNOWLEDGE_VERSION:"+id+":"+sourceVersion;
        }
    }
    // 构造KnowledgeVersionActionConsent，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeVersionActionConsent {
        // 知识源乐观锁版本必须与请求快照一致。
        if(versionId<=0||expectedSourceVersion<0||expectedSourceVersion==Integer.MAX_VALUE||operation==null
                // 知识源乐观锁版本必须与请求快照一致；此项与上方条件共同决定是否允许继续。
                ||!operation.text(versionId,expectedSourceVersion).equals(confirmation))throw invalid();
        // 根据明确确认的版本操作判断是否进入本分支（operation==Operation.ROLLBACK)）。
        if(operation==Operation.ROLLBACK){
            // 根据回滚原因判断是否进入本分支（reason==null）；条件触发则输入字段或业务规则校验失败的错误。
            if(reason==null)throw invalid();
            // 更新 reason（回滚原因）为reason.replace("\r\n","\n").strip()（回滚原因）。
            reason=reason.replace("\r\n","\n").strip();
            // 根据回滚原因判断是否进入本分支（reason.isEmpty()||reason.codePoints().allMatch(c->Character.isWhitespace(c)||Character.isSpaceChar(c))）。
            if(reason.isEmpty()||reason.codePoints().allMatch(c->Character.isWhitespace(c)||Character.isSpaceChar(c))
                    // 根据回滚原因判断是否进入本分支（reason.codePointCount(0,reason.length())>500||reason.codePoints().anyMatch(c->Character.isISOControl(c)&&c!='\n')）；此项与上方条件共同决定是否允许继续。
                    ||reason.codePointCount(0,reason.length())>500||reason.codePoints().anyMatch(c->Character.isISOControl(c)&&c!='\n'))throw invalid();
        }
        // 根据回滚原因判断是否进入本分支（reason!=null）；条件触发则输入字段或业务规则校验失败的错误。
        else if(reason!=null)throw invalid();
    }
    // 要求明确确认中的目标、源版本和动作与本次请求完全一致。
    public void requireMatches(long id,int sourceVersion,Operation action){
        // 知识源乐观锁版本必须与请求快照一致；条件触发则输入字段或业务规则校验失败的错误。
        if(versionId!=id||expectedSourceVersion!=sourceVersion||operation!=action)throw invalid();
    }
    // 生成明确确认文本的 UTF-8 摘要供审计匹配。
    public String confirmationSha256(){
        // 返回hash(confirmation)（内容摘要、绑定操作和目标的确认文本）。
        return hash(confirmation);
    }
    // 回滚原因存在时计算摘要，其他操作保留空值。
    public String reasonSha256(){
        // 返回reason==null?null:hash(reason)（回滚原因、内容摘要）。
        return reason==null?null:hash(reason);
    }
    // 按 UTF-8 计算稳定 SHA-256 文本摘要用于审计校验。
    private static String hash(String value){
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try{
            // 返回将摘要字节转成十六进制文本。
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        }
        // 运行环境不支持 SHA-256 时显式失败，禁止使用不可信摘要继续。
        catch(NoSuchAlgorithmException failure){
            // 中止无法保证状态一致的处理。
            throw new IllegalStateException("SHA-256 unavailable",failure);
        }
    }
    // 构造输入字段或业务规则校验失败的错误。
    private static ApiException invalid(){
        // 参数格式或边界不符合接口约定。
        return new ApiException(ErrorCode.VALIDATION_FAILED,"Use the exact action confirmation for this version and source version; rollback requires a reason of 1 to 500 characters.");
    }
}
