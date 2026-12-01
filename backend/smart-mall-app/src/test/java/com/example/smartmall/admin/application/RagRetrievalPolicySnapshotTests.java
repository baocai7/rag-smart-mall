// 声明引用上限与知识检索策略的一致快照所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.application;

// 引入 *：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：提供模拟依赖、行为配置及调用验证。
import static org.mockito.Mockito.*;
// 引入 *：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.*;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.*;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.*;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 TraceIdGenerator：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 Instant：处理业务时间、时区及有效期。
import java.time.Instant;
// 引入 *：使用集合、可选值、编码及文本工具。
import java.util.*;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;
// 引入 DataAccessResourceFailureException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DataAccessResourceFailureException;
// 引入 *：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.*;

// 覆盖引用上限与知识检索策略的一致快照的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class RagRetrievalPolicySnapshotTests {
    // 创建知识检索阈值与召回数量配置数据仓储的模拟对象，用于隔离依赖并控制测试输入。
    final KnowledgeRetrievalSettingsRepository repository=mock(KnowledgeRetrievalSettingsRepository.class);
    // 创建引用上限配置仓储的模拟对象，用于隔离依赖并控制测试输入。
    final AnswerCitationSettingsRepository citations=mock(AnswerCitationSettingsRepository.class);
    // 创建当前请求身份提供器的模拟对象，用于隔离依赖并控制测试输入。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 取得知识检索阈值与召回数量配置对象，保存为settings供后续使用。
    final KnowledgeRetrievalSettingsService settings=new KnowledgeRetrievalSettingsService(repository,KnowledgeRetrievalSettings.defaults(),principals,new TraceIdGenerator());
    // 取得回答引用数量配置对象，保存为citationSettings供后续使用。
    final AnswerCitationSettingsService citationSettings=new AnswerCitationSettingsService(citations,new AnswerCitationLimit(5),principals,new TraceIdGenerator());
    // 取得引用上限与知识检索策略的一致快照对象，保存为引用上限与知识检索策略的一致快照应用服务供后续使用。
    final RagRetrievalPolicySnapshotService snapshot=new RagRetrievalPolicySnapshotService(settings,citations,citationSettings);
    // 取得按当前业务参数计算或拼接得到的值，保存为at供后续使用。
    final Instant at=Instant.parse("2026-10-30T10:00:00Z");
    // group。
    KnowledgeRetrievalSettingsRepository.Version group(int version){return new KnowledgeRetrievalSettingsRepository.Version(100+version,version,"{\"similarityThreshold\":0.6,\"bm25TopK\":2,\"knnTopK\":3}",false,"ACTIVE",at);}
    // legacy。
    List<KnowledgeRetrievalSettingsRepository.LegacyValue> legacy(String score){return List.of(
            // 传入LegacyValue对象，对应上方调用或结果构造中的参数。
            new KnowledgeRetrievalSettingsRepository.LegacyValue("rag.similarity_threshold",1,"{\"value\":"+score+"}",false,"ACTIVE",at),
            // 传入LegacyValue对象，对应上方调用或结果构造中的参数。
            new KnowledgeRetrievalSettingsRepository.LegacyValue("rag.bm25_top_k",1,"{\"value\":4}",false,"ACTIVE",at),
            // 传入LegacyValue对象，对应上方调用或结果构造中的参数。
            new KnowledgeRetrievalSettingsRepository.LegacyValue("rag.knn_top_k",1,"{\"value\":7}",false,"ACTIVE",at));}
    // 执行指定测试操作，核对 API 异常类型及业务错误码。
    void code(org.assertj.core.api.ThrowableAssert.ThrowingCallable work,ErrorCode code){assertThatThrownBy(work).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(code);}
    // 验证配置全部缺失时使用部署默认值，运行时读取无需用户身份。
    @Test void allAbsentUsesDeploymentDefaultsWithoutPrincipalChecks(){assertThat(snapshot.current()).isEqualTo(RagRetrievalPolicy.defaults());verifyNoInteractions(principals);}
    // 验证尚无新版分组配置时读取完整旧键集合。
    @Test void completeLegacyKeysAreConsumedBeforeAnyGroupPublication(){when(repository.legacy()).thenReturn(legacy("0.65"));var result=snapshot.current();assertThat(result.retrieval().minimumScore()).isEqualTo(.65);assertThat(result.retrieval().bm25TopK()).isEqualTo(4);assertThat(result.retrieval().knnTopK()).isEqualTo(7);}
    // 验证旧键缺失或损坏时不能静默回退默认值。
    @Test void partialOrCorruptLegacyCannotFallBackToDeploymentDefaults(){for(var rows:List.of(legacy("0.7").subList(0,2),legacy("-1"),legacy("0.1234560000000000001"))){when(repository.legacy()).thenReturn(rows);code(snapshot::current,ErrorCode.DEPENDENCY_UNAVAILABLE);}}
    // 验证已有分组配置时优先使用新版，不读取可能过期的旧键。
    @Test void groupPublicationSupersedesLegacyWithoutReadingItsPossiblyStaleValues(){when(repository.active()).thenReturn(Optional.of(group(2)));assertThat(snapshot.current().retrieval().bm25TopK()).isEqualTo(2);verify(repository,never()).legacy();}
    // 验证配置读取期间发生变更时拒绝混合版本结果。
    @Test void groupChangeDuringCombinedReadWithholdsMixedPolicy(){when(repository.active()).thenReturn(Optional.of(group(1)),Optional.of(group(2)));code(snapshot::current,ErrorCode.STATE_CONFLICT);}
    // 验证配置读取期间发生变更时拒绝混合版本结果。
    @Test void citationChangeDuringCombinedReadWithholdsMixedPolicy(){when(citations.active()).thenReturn(Optional.empty(),Optional.of(new AnswerCitationSettingsRepository.Version(999,1,"{\"maxCitations\":1}",false,"ACTIVE",at)));code(snapshot::current,ErrorCode.STATE_CONFLICT);}
    // 验证配置读取期间发生变更时拒绝混合版本结果。
    @Test void legacyChangeDuringCombinedReadWithholdsMixedPolicy(){when(repository.legacy()).thenReturn(legacy("0.65"),legacy("0.8"));code(snapshot::current,ErrorCode.STATE_CONFLICT);}
    // 验证依赖故障返回不可用结果，不能伪装成空队列、零计数或成功。
    @Test void dependencyFailureWithholdsPolicyWithoutConsultingAUser(){when(repository.active()).thenThrow(new DataAccessResourceFailureException("synthetic"));code(snapshot::current,ErrorCode.DEPENDENCY_UNAVAILABLE);verifyNoInteractions(principals);}
    // 验证组合策略的全部读取处于同一独立读已提交事务。
    @Test void oneIndependentReadCommittedTransactionOwnsAllConfigurationReads()throws Exception{var tx=RagRetrievalPolicySnapshotService.class.getMethod("current").getAnnotation(Transactional.class);assertThat(tx.propagation()).isEqualTo(Propagation.REQUIRES_NEW);assertThat(tx.isolation()).isEqualTo(Isolation.READ_COMMITTED);assertThat(tx.timeout()).isEqualTo(5);}
}
