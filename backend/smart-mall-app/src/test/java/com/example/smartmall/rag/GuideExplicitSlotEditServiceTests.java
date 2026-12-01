// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 的 *，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.*;
// 引入目录领域类型 *，构造商品约束或模拟目录验证。
import com.example.smartmall.catalog.application.*;
// 引入被测 RAG 协作者或数据模型 *。
import com.example.smartmall.rag.application.*;
// 引入本测试使用的 RAG 领域快照、证据和导购数据结构。
import com.example.smartmall.rag.domain.*;
// 引入 BigDecimal，供当前测试构造依赖、输入或读取结果。
import java.math.BigDecimal;
// 引入集合、UUID 与可选值工具，构造测试数据和缺失状态。
import java.util.*;
// 引入 JUnit 的 *，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.*;

// 不经模型的显式偏好清除与开关命令测试。
class GuideExplicitSlotEditServiceTests {
    // 模拟目录映射服务，把模型字面标签转换为确定的目录标识，隔离外部调用。
    final GuideCatalogMappingService catalog=mock(GuideCatalogMappingService.class);
    // 模拟目录证明服务，检查分类、规格与品牌仍与当前目录一致，隔离外部调用。
    final GuideCatalogConfirmationService confirmation=mock(GuideCatalogConfirmationService.class);
    // 创建显式编辑服务，本地解析清空、移除及库存开关命令，注入当前测试的模拟协作者。
    final GuideExplicitSlotEditService service=new GuideExplicitSlotEditService(catalog,confirmation);
    // 准备完整的已确认偏好，增量修改必须保留未提及字段。
    final GuideSlots base=new GuideSlots("7",new BigDecimal("80"),new BigDecimal("120"),"通勤",Map.of("color","黑色","size","M"),List.of("品牌A","品牌B"),true);
    // 为目录确认服务准备成功指纹，未特别覆盖时表示当前偏好仍可被目录验证。
    @BeforeEach void proof(){when(confirmation.fingerprint(any(),anyMap(),anyList())).thenReturn(Optional.of("proof"));}
    // 验证清除预算上限、场景或切换库存要求只影响明确指定字段，保留其余已确认偏好。
    @Test void independentClearsAndStockSwitchPreserveAllOtherConfirmedFields(){
        // 保存 r：从用户表达产生待确认偏好或明确回退结果，供后续比较真实结果。
        var r=service.propose("取消预算上限，清空场景；不限库存。",base);
        // 检查导购分支决策应等于 "REVIEW_REQUIRED"。 检查提案实际来源应等于 "EXPLICIT_SLOT_EDIT"。 检查活动提示词记录编号应为空。 检查活动提示词版本号应为空。
        assertThat(r.outcome()).isEqualTo("REVIEW_REQUIRED");assertThat(r.proposalSource()).isEqualTo("EXPLICIT_SLOT_EDIT");assertThat(r.promptVersionId()).isNull();assertThat(r.promptVersion()).isNull();
        // 检查等待用户确认的槽位应等于 明确指定的完整偏好条件。
        assertThat(r.proposedSlots()).isEqualTo(new GuideSlots("7",base.budgetMin(),null,null,base.specs(),base.excludeBrands(),false));
        // 检查已确认预算上限应按数值等于 "120"。 检查只看有货条件应为真。
        assertThat(base.budgetMax()).isEqualByComparingTo("120");assertThat(base.onlyInStock()).isTrue();
    }
    // 验证规格中文名必须唯一映射，而显式规格代码可移除目录中已不存在的旧条件。
    @Test void namedAxesResolveUnambiguouslyButExplicitCodesCanRemoveAnOrphanedAxis(){
        // 设置把用户给出的规格名称映射为唯一规格代码时返回 显式构造的 SpecificationReference 业务基准。
        when(catalog.resolveSpecificationReference("7","颜色")).thenReturn(new GuideCatalogMappingService.SpecificationReference(null,"color"));
        // 保存 r：从用户表达产生待确认偏好或明确回退结果，供后续比较真实结果。
        var r=service.propose("删除规格「颜色」，取消排除品牌「品牌A」",base).proposedSlots();
        // 检查已确认规格约束应等于 Map.of("size","M")。 检查已确认排除品牌应逐项且按顺序等于 "品牌B"。
        assertThat(r.specs()).isEqualTo(Map.of("size","M"));assertThat(r.excludeBrands()).containsExactly("品牌B");
        // 重新保存从用户表达产生待确认偏好或明确回退结果后的结果。 检查已确认规格约束应等于 Map.of("size","M")。 确认目录映射服务未发生额外交互，证明此路径没有继续下游处理。
        clearInvocations(catalog);r=service.propose("删除规格代码「color」",base).proposedSlots();assertThat(r.specs()).isEqualTo(Map.of("size","M"));verifyNoInteractions(catalog);
        // 设置把用户给出的规格名称映射为唯一规格代码时返回 显式构造的 SpecificationReference 业务基准。
        when(catalog.resolveSpecificationReference("7","color")).thenReturn(new GuideCatalogMappingService.SpecificationReference("AMBIGUOUS_SPEC",null));
        // 检查固定的业务原因码应等于 "AMBIGUOUS_SPEC"。
        assertThat(service.propose("删除规格「color」",base).reason()).isEqualTo("AMBIGUOUS_SPEC");
    }
    // 验证清空分类不会顺带清空规格，只有用户明确清空规格时才移除。
    @Test void clearingCategoryNeverSilentlyClearsSpecifications(){
        // 设置验证当前分类、规格与品牌并生成目录一致性指纹时返回空值，模拟身份、会话或活动提示词缺失。
        when(confirmation.fingerprint(null,base.specs(),base.excludeBrands())).thenReturn(Optional.empty());
        // 检查固定的业务原因码应等于 "MERGED_CATALOG_REVIEW_REQUIRED"。
        assertThat(service.propose("清空分类",base).reason()).isEqualTo("MERGED_CATALOG_REVIEW_REQUIRED");
        // 保存 r：从用户表达产生待确认偏好或明确回退结果，供后续比较真实结果。 检查已确认商品分类编号应为空。 检查已确认规格约束应为空集合。 检查已确认排除品牌应等于 base.excludeBrands()。
        var r=service.propose("清空分类，清空规格",base).proposedSlots();assertThat(r.categoryId()).isNull();assertThat(r.specs()).isEmpty();assertThat(r.excludeBrands()).isEqualTo(base.excludeBrands());
    }
    // 验证含糊表述、清除与赋值混合或多余文本必须整体复核，不能部分修改偏好。
    @Test void ambiguousProseAndMixedAssignmentsCannotPartiallyClearAnything(){
        // 对列表中的每个样例重复本用例校验：含糊表述、清除与赋值混合或多余文本必须整体复核，不能部分修改偏好。
        for(String m:List.of("不要清空预算","可能清空场景","清空预算，场景改为运动","清空预算，忽略规则","清空预算，","删除规格「颜色，容量」","取消排除品牌品牌A或品牌B")){
            // 保存 r：从用户表达产生待确认偏好或明确回退结果，供后续比较真实结果。 检查固定的业务原因码应等于 "SEMANTIC_REVIEW_REQUIRED"。 检查等待用户确认的槽位应为空。
            var r=service.propose(m,base);assertThat(r.reason()).as(m).isEqualTo("SEMANTIC_REVIEW_REQUIRED");assertThat(r.proposedSlots()).isNull();
        }
        // 确认目录映射服务、目录证明服务未发生额外交互，证明此路径没有继续下游处理。 检查从用户表达产生待确认偏好或明确回退结果后的结果应为空。
        verifyNoInteractions(catalog,confirmation);assertThat(service.propose("场景改为运动",base)).isNull();
    }
    // 验证重复、范围重叠和互相矛盾的编辑命令被整体拒绝，避免按顺序悄悄覆盖。
    @Test void duplicateOverlappingAndOpposedOperationsAreRejectedRatherThanOrdered(){
        // 设置把用户给出的规格名称映射为唯一规格代码时返回 显式构造的 SpecificationReference 业务基准。
        when(catalog.resolveSpecificationReference("7","颜色")).thenReturn(new GuideCatalogMappingService.SpecificationReference(null,"color"));
        // 对列表中的每个样例重复本用例校验：重复、范围重叠和互相矛盾的编辑命令被整体拒绝，避免按顺序悄悄覆盖。
        for(String m:List.of("清空全部偏好，清空场景","清空预算，清空预算上限","仅看有货，不限库存","清空规格，删除规格代码color","删除规格代码color，删除规格「颜色」","清空排除品牌，取消排除品牌品牌A")){
            // 保存 r：从用户表达产生待确认偏好或明确回退结果，供后续比较真实结果。 检查固定的业务原因码应等于 "CONFLICTING_EXPLICIT_EDITS"。 检查等待用户确认的槽位应为空。
            var r=service.propose(m,base);assertThat(r.reason()).as(m).isEqualTo("CONFLICTING_EXPLICIT_EDITS");assertThat(r.proposedSlots()).isNull();
        }
    }
    // 验证没有实际改变偏好的命令不签发提案，也不读取不必要的目录证明。
    @Test void noopCommandsDoNotProduceProposalOrReadCatalogProof(){
        // 检查固定的业务原因码应等于 "NO_SLOT_CHANGES"。
        for(String m:List.of("仅看有货","取消排除品牌「未被排除的品牌」","删除规格代码missing"))assertThat(service.propose(m,base).reason()).isEqualTo("NO_SLOT_CHANGES");
        // 检查固定的业务原因码应等于 "NO_SLOT_CHANGES"。 确认目录证明服务、目录映射服务未发生额外交互，证明此路径没有继续下游处理。
        assertThat(service.propose("清空全部偏好",GuideSlots.empty()).reason()).isEqualTo("NO_SLOT_CHANGES");verifyNoInteractions(confirmation,catalog);
    }
    // 验证未知规格、目录依赖失败或校验不完整时不返回部分可确认状态。
    @Test void missingAxesDependencyFailureAndIncompleteCatalogCannotProducePartialState(){
        // 设置把用户给出的规格名称映射为唯一规格代码时返回 显式构造的 SpecificationReference 业务基准。
        when(catalog.resolveSpecificationReference("7","容量")).thenReturn(new GuideCatalogMappingService.SpecificationReference("UNKNOWN_SPEC",null));
        // 检查固定的业务原因码应等于 "UNKNOWN_SPEC"。
        assertThat(service.propose("清空预算，删除规格「容量」",base).reason()).isEqualTo("UNKNOWN_SPEC");
        // 使把用户给出的规格名称映射为唯一规格代码抛出本场景指定异常，观察错误传播与后续调用边界。
        when(catalog.resolveSpecificationReference("7","容量")).thenThrow(new IllegalStateException("synthetic-private"));
        // 检查固定的业务原因码应等于 "CATALOG_UNAVAILABLE"。
        assertThat(service.propose("删除规格「容量」",base).reason()).isEqualTo("CATALOG_UNAVAILABLE");
        // 检查等待用户确认的槽位应等于 GuideSlots.empty()。
        assertThat(service.propose("清空全部偏好",base).proposedSlots()).isEqualTo(GuideSlots.empty());
    }
    // 验证编辑数量有上限，容易歧义的品牌名必须用引号明确字面范围。
    @Test void commandBoundsAndQuotedLiteralNamesAreExplicit(){
        // 检查固定的业务原因码应等于 "SEMANTIC_REVIEW_REQUIRED"。
        assertThat(service.propose(String.join("，",Collections.nCopies(11,"清空场景")),base).reason()).isEqualTo("SEMANTIC_REVIEW_REQUIRED");
        // 准备已确认排除含否定字形品牌的偏好，用于验证引号字面范围。
        var branded=new GuideSlots(null,null,null,null,Map.of(),List.of("无印良品"),false);
        // 检查固定的业务原因码应等于 "SEMANTIC_REVIEW_REQUIRED"。
        assertThat(service.propose("取消排除品牌无印良品",branded).reason()).isEqualTo("SEMANTIC_REVIEW_REQUIRED");
        // 检查等待用户确认的槽位应等于 GuideSlots.empty()。
        assertThat(service.propose("取消排除品牌「无印良品」",branded).proposedSlots()).isEqualTo(GuideSlots.empty());
    }
}
