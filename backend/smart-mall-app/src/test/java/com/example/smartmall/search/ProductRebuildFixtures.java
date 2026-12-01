// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入固定时钟、日期和租约期限类型。
import java.time.*;
// 引入集合或可选值工具 UUID，组织候选、查询条件和测试数据。
import java.util.UUID;
// 生成重建测试中的固定命令、任务状态、修复来源和租约，供多个测试复用。
final class ProductRebuildFixtures {
    // 固定 NS 的测试输入为 "rebuild-test",HASH="a".repeat(64)，保证边界条件可重复。
    static final String NS="rebuild-test",HASH="a".repeat(64);
    // 保存 NOW：LocalDateTime，来自调用 LocalDateTime.of(2026,10,27,2,0)。
    static final LocalDateTime NOW=LocalDateTime.of(2026,10,27,2,0);
    // 生成带精确确认文案的合法命令，绑定请求 UUID、代际及预算或清理 UUID。
    static ProductRebuildCommand command(){
        // 返回构造绑定幂等 UUID、预期代际、契约指纹与预算的 REBUILD 确认得到的测试数据或业务结果。
        return new ProductRebuildCommand(UUID.fromString("00000000-0000-0000-0000-000000000007"),1,HASH,10,12,"REBUILD");}
    // 按处理数量、预算和游标生成 BUILDING 重建任务，便于构造边界状态。
    static ProductRebuildJob job(int processed,int reserved,long cursor,int maxProducts,int maxCalls){
        // 返回构造重建来源/目标代际、预算、检查点、状态、租约与修复来源得到的测试数据或业务结果。
        return new ProductRebuildJob(10,"PR-10",NS,7,"b".repeat(64),1,2,2,HASH,maxProducts,maxCalls,processed,reserved,cursor,"BUILDING",null,"owner","token",NOW.plusSeconds(60),NOW,NOW,null);}
    // 复制任务的身份、预算和修复来源，仅替换指定状态与错误。
    static ProductRebuildJob status(ProductRebuildJob j,String status,String error){
        // 返回构造重建来源/目标代际、预算、检查点、状态、租约与修复来源得到的测试数据或业务结果。
        return new ProductRebuildJob(j.id(),j.jobNo(),j.namespace(),j.requestedBy(),j.requestHash(),j.sourceGeneration(),j.targetGeneration(),j.embeddingDimensions(),j.contractFingerprint(),j.maxProducts(),j.maxEmbeddingCalls(),j.processedCount(),j.reservedEmbeddingCalls(),j.scanAfterId(),status,error,j.leaseOwner(),j.leaseToken(),j.leaseUntil(),j.createdAt(),j.startedAt(),j.finishedAt(),j.repairProductId(),j.repairSourceJobId());}
    // 构造单商品修复命令，或给任务绑定目标商品和已发布来源，限定后续权限与成本。
    static ProductRebuildJob repair(ProductRebuildJob j,long productId){
        // 返回构造重建来源/目标代际、预算、检查点、状态、租约与修复来源得到的测试数据或业务结果。
        return new ProductRebuildJob(j.id(),j.jobNo(),j.namespace(),j.requestedBy(),j.requestHash(),j.sourceGeneration(),j.targetGeneration(),j.embeddingDimensions(),j.contractFingerprint(),j.maxProducts(),j.maxEmbeddingCalls(),j.processedCount(),j.reservedEmbeddingCalls(),j.scanAfterId(),j.status(),j.errorCode(),j.leaseOwner(),j.leaseToken(),j.leaseUntil(),j.createdAt(),j.startedAt(),j.finishedAt(),productId,5L);}
    // 生成测试租约，保留任务身份、所有者、令牌和有效期。
    static ProductRebuildClaim claim(){
        // 返回构造带任务与拥有者令牌的重建租约得到的测试数据或业务结果。
        return new ProductRebuildClaim(job(0,0,0,10,12),"owner","token");}
}
