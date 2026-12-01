// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：JUnit 测试生命周期与场景标记。
import static org.junit.jupiter.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;

// 引入 *：知识模块业务服务与内部结果类型。
import com.example.smartmall.knowledge.application.*;
// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 *：UTC 时间、时长和租约截止时间计算。
import java.time.*;
// 引入 *：集合、可选值及数据校验。
import java.util.*;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 ArgumentCaptor：Mockito 依赖模拟与交互验证。
import org.mockito.ArgumentCaptor;

// 验证按配置轮询领取索引任务，每次领取使用新的 worker 标识并限制单轮处理数量的正常路径、边界与失败保护。
class KnowledgeIndexJobSchedulerTests {
    // 标记独立业务场景测试。
    @Test
    // 验证轮询每次只领一个任务，使用唯一持有者标识并遵守单轮数量限制。
    void claimsOneAtATimeWithUniqueOwnersAndHonorsPollBound() {
        // 创建 leases 的模拟依赖，用于限定外部交互和故障。
        var leases = mock(KnowledgeIndexJobWorkerService.class);
        // 创建 executor 的模拟依赖，用于限定外部交互和故障。
        var executor = mock(KnowledgeIndexJobExecutor.class);
        // 建立 claim（本 worker 持有的任务领取凭据）：一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
        var claim = new KnowledgeIndexJobClaim(1, "job", 2, KnowledgeIndexStage.SPLIT, 0, LocalDateTime.now());
        // 模拟 校验领取条件后取得唯一、有限有效期的处理租约；本场景返回 固定样本或只读集合。
        when(leases.claim(anyString(), eq(1))).thenReturn(List.of(claim));
        // 建立 properties（模块运行配置）：KnowledgeIndexWorkerProperties 数据。
        var properties = new KnowledgeIndexWorkerProperties(true, 2, 5000, 0, 20000, Duration.ofMinutes(10));
        // 提供当前测试或业务映射需要的具体数据样本：KnowledgeIndexJobScheduler 数据。
        new KnowledgeIndexJobScheduler(leases, executor, properties).poll();
        // 计算并保存 owners（owners）：ArgumentCaptor.forClass(String.class)。
        var owners = ArgumentCaptor.forClass(String.class);
        // 确认按声明次数调用：校验领取条件后取得唯一、有限有效期的处理租约。
        verify(leases, times(2)).claim(owners.capture(), eq(1));
        // 读取owners提供的 getAllValues 值，供当前校验或结果映射使用。
        assertEquals(2, new HashSet<>(owners.getAllValues()).size());
        // 逐项处理owners.getAllValues()) verify(executor).execute(claim, owner（任务执行器、本 worker 持有的任务领取凭据、上传文件所有者标识），当前项为 owner（上传文件所有者标识）。
        for (String owner : owners.getAllValues()) verify(executor).execute(claim, owner);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证任务队列为空时停止本轮扫描，避免无效忙循环。
    void emptyQueueDoesNotBusyLoop() {
        // 创建 leases 的模拟依赖，用于限定外部交互和故障。
        var leases = mock(KnowledgeIndexJobWorkerService.class);
        // 创建 executor 的模拟依赖，用于限定外部交互和故障。
        var executor = mock(KnowledgeIndexJobExecutor.class);
        // 模拟 校验领取条件后取得唯一、有限有效期的处理租约；本场景返回 固定样本或只读集合。
        when(leases.claim(anyString(), eq(1))).thenReturn(List.of());
        // 提供当前测试或业务映射需要的具体数据样本：KnowledgeIndexJobScheduler 数据。
        new KnowledgeIndexJobScheduler(leases, executor, new KnowledgeIndexWorkerProperties()).poll();
        // 确认只调用一次：校验领取条件后取得唯一、有限有效期的处理租约。
        verify(leases, times(1)).claim(anyString(), eq(1));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(executor);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 settingsRejectUnsafeHeartbeatAndUnboundedWork：查询或后台处理数量始终有界。
    void settingsRejectUnsafeHeartbeatAndUnboundedWork() {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThrows(IllegalArgumentException.class, () -> new KnowledgeIndexWorkerProperties(
                // 声明 1，承载当前方法或结果结构的对应业务数据。
                true, 1, 5000, 0, 60000, Duration.ofMinutes(10)));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThrows(IllegalArgumentException.class, () -> new KnowledgeIndexWorkerProperties(
                // 声明 1000，承载当前方法或结果结构的对应业务数据。
                true, 1000, 5000, 0, 20000, Duration.ofMinutes(10)));
    }
}
