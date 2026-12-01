// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入商品目录能力，映射用户标签并复核当前商品事实。
import com.example.smartmall.catalog.application.GuideProductCard;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.*;
// 引入统一策略配置，在检索、引用或限流边界复用参数校验。
import com.example.smartmall.shared.model.RagRetrievalPolicy;
// 引入统一策略配置，在检索、引用或限流边界复用参数校验。
import com.example.smartmall.shared.model.RagRetrievalPolicyProvider;
// 固定摘要输入编码，保证跨环境哈希一致。
import java.nio.charset.StandardCharsets;
// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import java.security.MessageDigest;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.*;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.CancellationException;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Propagation;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Transactional;

/** At most three product-scoped retrievals. Reasons are exact excerpts, never generated suitability claims. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 最多为三张商品卡检索商品专属知识，逐项校验资料并使用原文摘录作为依据。
public class GuideRecommendationEvidenceService {
    // 保存知识检索端口。
    private final RagKnowledgeRetrievalPort retrieval;
    // 保存本次检索与引用策略提供器。
    private final RagRetrievalPolicyProvider policies;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideRecommendationEvidenceService(RagKnowledgeRetrievalPort retrieval){this(retrieval,RagRetrievalPolicy::defaults);}
    // 指定 Spring 运行时使用的完整依赖构造器。
    @org.springframework.beans.factory.annotation.Autowired
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideRecommendationEvidenceService(RagKnowledgeRetrievalPort retrieval,RagRetrievalPolicyProvider policies){this.retrieval=retrieval;this.policies=policies;}

    // 禁止在已有数据库事务中执行本方法，避免模型或搜索调用占用事务锁。
    @Transactional(propagation=Propagation.NEVER)
    // 按商品身份检索并校验原文证据，在引用上限内构建卡片、命中和引用快照。
    public Result explain(List<GuideProductCard> cards,Runnable checkCurrent){
        // 拒绝不符合该业务对象或参数契约的输入。
        if(cards==null || cards.size()>3 || checkCurrent==null)throw new IllegalArgumentException("Invalid guide evidence request.");
        // 要求必需输入或依赖存在，避免在业务途中出现空指针。
        var policy=Objects.requireNonNull(policies.current(),"retrieval policy");
        // 建立用于收集本轮展示的商品卡快照的列表，按后续处理顺序逐项加入。
        var products=new ArrayList<GuidePlanSnapshot.Product>();var candidates=new ArrayList<RagRetrievalCandidate>();
        // 建立用于收集连续编号的引用快照集合的列表，按后续处理顺序逐项加入。
        var citations=new ArrayList<CitationSnapshot>();
        // 每张卡都独立限定商品检索范围，并在依赖调用间复核本轮状态。
        for(var card:cards){
            // 重新检查本轮仍具有当前状态与归属，防止返回过时结果。
            checkCurrent.run();
            // 读取可公开展示的商品信息，作为本轮后续校验和返回的依据。
            var publicCard=card.product();
            // 构造不可变的历史或状态快照，固定当前处理阶段所需的字段。
            var snapshot=new GuidePlanSnapshot.Card(publicCard.id(),publicCard.title(),publicCard.brand(),publicCard.cover(),
                    publicCard.categoryId(),publicCard.categoryName(),publicCard.subtitle(),publicCard.defaultSkuId());
            // 达到本次回答捕获的引用上限后，不再访问后续商品的知识检索。
            if(citations.size()>=policy.citations().maxCitations()){
                // 仍展示商品卡和匹配价格，但明确标记本商品摘录因引用上限而缺失。
                products.add(new GuidePlanSnapshot.Product(snapshot,card.matchingPrice(),unavailable("CITATION_LIMIT_REACHED")));
                // 当前商品已得到明确结果，继续处理后续商品。
                continue;
            }
            // 声明当前商品资料是否可用的明确状态，由随后受保护的调用赋值。
            GuidePlanSnapshot.Recommendation recommendation;
            try {
                // Product title is a bounded retrieval query. No hidden preferences or arbitrary model instructions are injected.
                // 执行知识检索，并由返回的证据决策决定是否允许使用。
                var result=retrieval.retrieve(publicCard.title(),publicCard.id(),policy);
                // 重新检查本轮仍具有当前状态与归属，防止返回过时结果。
                checkCurrent.run();
                // 仅从通过证据门槛的结果中挑选与当前商品精确关联的候选，找不到时不生成来源摘录。
                var selected=result.decision().type()==RagKnowledgeRetrievalPort.DecisionType.ALLOW
                        ?result.decision().selected().stream().filter(c->publicCard.id().equals(c.productId())).findFirst():Optional.<RagKnowledgeRetrievalPort.Candidate>empty();
                // 没有通过门禁且商品身份完全一致的证据时，明确记录缺少商品资料。
                if(selected.isEmpty())recommendation=unavailable("NO_PRODUCT_EVIDENCE");
                // 找到商品专属证据后，先严格复核完整身份、分数、正文和摘要。
                else {
                    // 取得已筛出的当前商品候选证据，并核对最低相关性及来源定位契约。
                    var evidence=selected.get();validate(evidence,policy.retrieval().minimumScore());
                    // 读取从一开始的引用序号，作为本轮后续校验和返回的依据。
                    int ordinal=citations.size()+1;
                    // 记录检索渠道、排名、知识身份、分数和内容哈希。
                    var hit=new RetrievalHitSnapshot("RRF",ordinal,id(evidence.chunkId()),id(evidence.sourceId()),id(evidence.versionId()),
                            id(evidence.productId()),evidence.score(),false,evidence.pageFrom(),evidence.contentHash(),"{\"usage\":\"EXTRACTIVE_GUIDE\"}");
                    // 把命中定位与实际正文、来源标题及版本保存在同一候选快照。
                    candidates.add(new RagRetrievalCandidate(hit,evidence.content(),evidence.sourceTitle(),evidence.sourceVersion()));
                    // 固定本次引用的来源身份、版本、序号、页码和原文。
                    citations.add(new CitationSnapshot(hit.sourceId(),hit.knowledgeVersionId(),hit.chunkId(),hit.productId(),ordinal,
                            hit.pageNo(),evidence.sourceTitle(),evidence.sourceVersion(),evidence.quote()));
                    // 构造当前商品资料是否可用的明确状态，固定当前处理阶段所需的字段。
                    recommendation=new GuidePlanSnapshot.Recommendation("AVAILABLE","EXACT_PRODUCT_QUOTE",evidence.quote(),ordinal);
                }
            // 保留取消语义向上传播，让调用方执行统一清理。
            } catch(CancellationException ex){throw ex;}
            // 将无效结构或参数视为不可靠输出，停止继续使用该结果。
            catch(IllegalArgumentException ex){recommendation=unavailable("INVALID_EVIDENCE");}
            // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
            catch(RuntimeException ex){
                // 以取消异常终止旧工作，避免继续提交不再有效的结果。
                if(Thread.currentThread().isInterrupted())throw new CancellationException("Guide evidence cancelled.");
                // 当前商品证据检索失败，明确记录 RETRIEVAL_UNAVAILABLE，不把缺少资料解释为商品不适合。
                recommendation=unavailable("RETRIEVAL_UNAVAILABLE");
            }
            // 把原目录卡、匹配 SKU 价格与实际资料状态组合成展示快照。
            products.add(new GuidePlanSnapshot.Product(snapshot,card.matchingPrice(),recommendation));
        }
        // 重新检查本轮仍具有当前状态与归属，防止返回过时结果。
        checkCurrent.run();return new Result(products,candidates,citations);
    }
    // 构建当前商品资料不可用的状态与原因，不生成未经证实的推荐理由。
    private static GuidePlanSnapshot.Recommendation unavailable(String reason){return new GuidePlanSnapshot.Recommendation("UNAVAILABLE",reason,null,null);}
    // 将证据定位 ID 限制为正十进制整数，防止无效标识进入引用。
    private static long id(String value){
        // 拒绝不符合该业务对象或参数契约的输入。
        if(value==null || !value.matches("[1-9][0-9]{0,18}"))throw new IllegalArgumentException("Invalid evidence ID.");
        // 通过正十进制格式检查后解析数据库 long 身份。
        return Long.parseLong(value);
    }
    // 验证当前证据的可用状态、分数、文本边界、版本、页码及内容哈希。
    private static void validate(RagKnowledgeRetrievalPort.Candidate c,double minimumScore){
        // 来源、版本、分块和商品 ID 均必须能解析为有效正整数。
        id(c.sourceId());id(c.versionId());id(c.chunkId());id(c.productId());
        // 资料必须已启用并复核，分数达阈值，正文包含摘录且标题、版本和页码均有效。
        if(!c.activeAndVerified() || !Double.isFinite(c.score()) || c.score()<minimumScore || c.score()>1
                || !safe(c.content(),32000) || !safe(c.quote(),500) || !c.content().contains(c.quote()) || !safe(c.sourceTitle(),255)
                || c.sourceVersion()==null || c.sourceVersion()<1 || (c.pageFrom()==null)!=(c.pageTo()==null)
                || c.pageFrom()!=null && (c.pageFrom()<1 || c.pageTo()<c.pageFrom()))throw new IllegalArgumentException("Invalid evidence.");
        try {
            // 对确定编码计算 SHA-256，用于内容身份或幂等一致性检查。
            String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(c.content().getBytes(StandardCharsets.UTF_8)));
            // 拒绝不符合该业务对象或参数契约的输入。
            if(!hash.equals(c.contentHash()))throw new IllegalArgumentException("Invalid evidence hash.");
        // 报告系统依赖或内部事实不完整，阻止输出伪成功结果。
        }catch(java.security.NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}
    }
    // 要求文本非空、未超长且不含控制字符。
    private static boolean safe(String s,int max){return s!=null && !s.isBlank() && s.length()<=max && s.chars().noneMatch(Character::isISOControl);}
    // 返回补充来源摘录的商品列表、请求内候选证据和供消息持久化的引用快照。
    public record Result(List<GuidePlanSnapshot.Product> products,List<RagRetrievalCandidate> candidates,List<CitationSnapshot> citations){
        // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
        public Result{products=List.copyOf(products);candidates=List.copyOf(candidates);citations=List.copyOf(citations);}
    }
}
