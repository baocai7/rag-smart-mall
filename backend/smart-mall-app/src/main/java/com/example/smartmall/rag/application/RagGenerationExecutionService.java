// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagConcurrencyAdmission;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagSseEvent;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Objects;
// 引入原子变量，协调流任务、取消和清理之间的跨线程竞争。
import java.util.concurrent.atomic.AtomicBoolean;
// 使用回调传递流事件，不绑定具体传输实现。
import java.util.function.Consumer;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;

/**
 * Connects Redis admission to the bounded generation worker.
 *
 * <p>The permit is acquired before queueing and released in the worker's finally block. Queue
 * rejection also releases it synchronously, so capacity cannot be leaked by an executor failure.</p>
 */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 排队前获取并发许可，任务结束、取消或拒绝入队时保证许可只释放一次。
public class RagGenerationExecutionService {

    // 保存并发许可准入器。
    private final RagConcurrencyAdmission admission;
    // 保存有界流任务或传输入口。
    private final RagStreamExecutionService streams;

    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public RagGenerationExecutionService(RagConcurrencyAdmission admission,
            RagStreamExecutionService streams) {
        // 装配并发许可准入器。
        this.admission = Objects.requireNonNull(admission, "admission");
        // 装配有界流任务或传输入口。
        this.streams = Objects.requireNonNull(streams, "streams");
    }

    // 排队执行受取消令牌约束的流工作，并返回可取消、可等待的句柄。
    public RagStreamExecutionService.StreamHandle start(ConversationOwner owner,
            RagStreamExecutionService.StreamWork work, Consumer<RagSseEvent> sink) {
        // 要求必需输入或依赖存在，避免在业务途中出现空指针。
        Objects.requireNonNull(owner, "owner");
        // 要求必需输入或依赖存在，避免在业务途中出现空指针。
        Objects.requireNonNull(work, "work");
        // 要求必需输入或依赖存在，避免在业务途中出现空指针。
        Objects.requireNonNull(sink, "sink");
        // 读取排队前获取的并发许可，作为本轮后续校验和返回的依据。
        RagConcurrencyAdmission.Permit permit = admission.acquire(owner);
        // 建立后台工作与尚未启动取消路径的原子处理权标记，只有一条路径可获胜。
        AtomicBoolean claimed = new AtomicBoolean();
        // 初始化并发许可是否已释放的原子标记，由参与工作与清理的线程原子更新。
        AtomicBoolean released = new AtomicBoolean();
        // 原子释放标记保证无论由完成、取消或入队失败收尾，并发许可都只归还一次。
        Runnable release = () -> { if (released.compareAndSet(false, true)) permit.close(); };
        try {
            // 读取当前后台任务的取消与等待句柄，作为本轮后续校验和返回的依据。
            var handle = streams.start((token, guardedSink) -> {
                // 只有后台工作或取消处理中的一个路径能取得处理权，失败者直接返回。
                if (!claimed.compareAndSet(false, true)) return;
                try {
                    // 检查调用是否已被取消，避免取消后继续检索、生成或推送。
                    token.throwIfCancelled();
                    // 把取消令牌和受保护事件出口传给实际后台工作。
                    work.run(token, guardedSink);
                // 无论工作成功、失败或取消，都执行此处登记的资源清理。
                } finally {
                    // 按原子释放标记归还并发许可，保证竞争路径不重复释放。
                    release.run();
                }
            }, sink);
            // 任务尚未开始即取消时，由取消回调负责归还许可。
            handle.onCancellation(() -> {
                // 取消路径若先取得处理权则释放许可；工作已开始则由工作 finally 负责。
                if (claimed.compareAndSet(false, true)) release.run();
            });
            // 返回当前后台任务的取消与等待句柄。
            return handle;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (RuntimeException exception) {
            // 按原子释放标记归还并发许可，保证竞争路径不重复释放。
            release.run();
            // 保留原始业务或取消异常，交给上层统一响应与资源清理。
            throw exception;
        }
    }
}
