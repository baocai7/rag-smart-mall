// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;
// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入固定时钟、日期和租约期限类型。
import java.time.*;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 集中生成清理测试用的命名空间、固定时钟、任务和精确候选复核数据。
final class ProductCleanupTestData{
    // 固定 NS 的测试输入为 "cleanup-test",HASH="a".repeat(64)，保证边界条件可重复。
    static final String NS="cleanup-test",HASH="a".repeat(64);
    // 保存 NOW：LocalDateTime，来自调用 LocalDateTime.of(2026,10,27,14,0)。
    static final LocalDateTime NOW=LocalDateTime.of(2026,10,27,14,0);
    // 按状态和删除尝试次数构造清理任务，其余身份、确认和租约字段固定。
    static ProductCleanupTask task(String status,int attempts){
        // 返回构造清理索引代际、UUID、确认哈希、尝试预算、状态和租约得到的测试数据或业务结果。
        return new ProductCleanupTask(100,"PC-100",NS,20,7,7,HASH,2,2,"uuid-2",HASH,status,attempts,Math.min(attempts,3),null,null,"owner","token",NOW.plusSeconds(60),NOW,NOW,null);}
    // 生成带精确确认文案的合法命令，绑定请求 UUID、代际及预算或清理 UUID。
    static ProductCleanupCommand command(){
        // 返回构造绑定来源任务、物理索引、UUID 和候选指纹的 DELETE_INDEX 确认得到的测试数据或业务结果。
        return new ProductCleanupCommand(UUID.fromString("00000000-0000-0000-0000-000000000001"),20,NS+"_product_v2","uuid-2",HASH,"DELETE_INDEX");}
    // 生成包含路由、历史终态任务和物理索引 UUID 的候选复核数据，资格由参数控制。
    static ProductIndexCleanupService.Review review(boolean eligible){
        // 构造 source：重建来源/目标代际、预算、检查点、状态、租约与修复来源，数据由本用例固定。
        var source=new ProductRebuildJob(20,"PR-20",NS,7,HASH,1,2,2,HASH,1,1,1,1,1,"PUBLISHED",null,null,null,null,NOW.minusDays(9),NOW.minusDays(9),NOW.minusDays(8));
        // 保存 snapshot：构造Snapshot。
        var snapshot=new ProductIndexCleanupSnapshotService.Snapshot(7,new ProductSearchIndexContract(NS,1,2),new ProductIndexRoute(6,2,null,null,8),null,3,List.of(source),NOW);
        // 保存 candidate：构造CleanupCandidate。
        var candidate=new ProductIndexCleanupService.CleanupCandidate("20",2,"PUBLISHED",source.finishedAt(),NS+"_product_v2",true,"uuid-2",eligible,List.of(),eligible?HASH:null);
        // 返回构造Review得到的测试数据或业务结果。
        return new ProductIndexCleanupService.Review(snapshot,new ProductIndexCleanupService.CleanupPage(List.of(candidate),null,6,6,8,3,7,NOW));}
}
