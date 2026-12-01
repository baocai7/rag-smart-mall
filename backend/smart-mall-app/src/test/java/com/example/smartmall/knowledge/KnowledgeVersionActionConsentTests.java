// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 KnowledgeVersionActionConsent：把用户确认严格绑定到版本、知识源乐观锁版本和具体操作；回滚还需有效原因及可审计摘要。
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent;
// 引入 Operation：Operation 提供的类型或方法支持。
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent.Operation;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 Stream：集合、可选值及数据校验。
import java.util.stream.Stream;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 ParameterizedTest：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 *：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.provider.*;

// 验证把用户确认严格绑定到版本、知识源乐观锁版本和具体操作；回滚还需有效原因及可审计摘要的正常路径、边界与失败保护。
class KnowledgeVersionActionConsentTests {
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Operation.class)
    // 验证明确确认必须同时绑定精确操作、内容版本和知识源乐观锁版本。
    void explicitConsentBindsExactActionTargetAndSourceVersion(Operation op){
        // 计算并保存 value（待校验值）：consent(op,op==Operation.ROLLBACK?"Synthetic rollback":null)（用户对目标、操作及源版本的明确确认、是否执行回滚发布）。
        var value=consent(op,op==Operation.ROLLBACK?"Synthetic rollback":null);
        // 要求明确确认中的目标、源版本和动作与本次请求完全一致。
        value.requireMatches(2,4,op);
        // 检查生成明确确认文本的 UTF-8 摘要供审计匹配，下方断言限定预期状态或数据。
        assertThat(value.confirmationSha256()).matches("[0-9a-f]{64}");
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->value.requireMatches(3,4,op));
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->value.requireMatches(2,5,op));
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->value.requireMatches(2,4,op==Operation.DISABLE?Operation.PUBLISH:Operation.DISABLE));
    }
    // 测试 normalizedUnicodeReasonHasStableUtf8AuditHash：内容摘要必须与登记元数据一致。
    @Test void normalizedUnicodeReasonHasStableUtf8AuditHash()throws Exception {
        // 计算并保存 value（待校验值）：consent(Operation.ROLLBACK,"  合成回滚原因\r\n核对旧版本😀  ")（用户对目标、操作及源版本的明确确认）。
        var value=consent(Operation.ROLLBACK,"  合成回滚原因\r\n核对旧版本😀  ");
        // 检查待校验值的回滚原因；要求精确等于 "合成回滚原因\n核对旧版本😀"。
        assertThat(value.reason()).isEqualTo("合成回滚原因\n核对旧版本😀");
        // 检查回滚原因存在时计算摘要，其他操作保留空值；要求精确等于 将摘要字节转成十六进制文本。
        assertThat(value.reasonSha256()).isEqualTo(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(value.reason().getBytes(java.nio.charset.StandardCharsets.UTF_8))));
    }
    // 测试 invalidReasons：非法输入在触及后续业务副作用前被拒绝。
    static Stream<String> invalidReasons(){
        // 返回Stream.of(null,"","  ","U+00a0","badU+0000reason","bad\rreason","bad\treason","x".repeat(501))。
        return Stream.of(null,"","  ","\u00a0","bad\u0000reason","bad\rreason","bad\treason","x".repeat(501));
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest(name="invalid-reason[{index}]") @MethodSource("invalidReasons")
    // 测试 invalidReasonCannotBecomeAuditableConsent：非法输入在触及后续业务副作用前被拒绝。
    void invalidReasonCannotBecomeAuditableConsent(String reason){
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->consent(Operation.ROLLBACK,reason));
    }
    // 测试 unicodeCodePointBoundaryIsBoundedWithoutSplittingCharacters：输入或处理数量的边界按约定生效。
    @Test void unicodeCodePointBoundaryIsBoundedWithoutSplittingCharacters(){
        // 检查consent(Operation.ROLLBACK,"😀".repeat(500)).reason().codePointCount(0,1000)（用户对目标、操作及源版本的明确确认、回滚原因）；要求精确等于 500。
        assertThat(consent(Operation.ROLLBACK,"😀".repeat(500)).reason().codePointCount(0,1000)).isEqualTo(500);
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->consent(Operation.ROLLBACK,"😀".repeat(501)));
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"PUBLISH","DISABLE"})
    // 验证非回滚操作携带原因时应拒绝，而非静默丢弃。
    void otherActionsCannotSilentlyDiscardReason(String action){
        // 构造输入字段或业务规则校验失败的错误。
        invalid(()->consent(Operation.valueOf(action),"unexpected reason"));
    }
    // 测试 missingOrForgedConfirmationIsRejected：不满足约束的输入或状态被拒绝。
    @Test void missingOrForgedConfirmationIsRejected(){
        // 逐项处理String 数据，当前项为 text（提取的正文）。
        for(String text:new String[]{null,"","PUBLISH_KNOWLEDGE_VERSION:3:4","PUBLISH_KNOWLEDGE_VERSION:2:5","ROLLBACK_KNOWLEDGE_VERSION:2:4"," PUBLISH_KNOWLEDGE_VERSION:2:4"})invalid(()->new KnowledgeVersionActionConsent(2,4,Operation.PUBLISH,text,null));
    }
    // 生成与本场景版本、源乐观锁和操作匹配的明确确认样本。
    KnowledgeVersionActionConsent consent(Operation op,String reason){
        // 返回KnowledgeVersionActionConsent 数据。
        return new KnowledgeVersionActionConsent(2,4,op,op.text(2,4),reason);
    }
    // 构造输入字段或业务规则校验失败的错误。
    void invalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable work){
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(work).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
