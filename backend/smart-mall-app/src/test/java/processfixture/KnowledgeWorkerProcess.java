// 声明 processfixture 包，归属跨进程故障模拟测试入口。
package processfixture;

// 引入 SmartMallApplication，用于项目内模块类型。
import com.example.smartmall.SmartMallApplication;
// 引入 KnowledgeIndexJobScheduler，用于项目内模块类型。
import com.example.smartmall.knowledge.application.KnowledgeIndexJobScheduler;
// 引入 SpringApplication，用于Spring 框架组件与集成接口。
import org.springframework.boot.SpringApplication;

/** Runs with production classes/dependencies and this class only, without the test classpath. */
// 独立测试进程入口：按合成故障场景启动知识任务工作器，验证跨进程处理与恢复行为。
public final class KnowledgeWorkerProcess {
    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private KnowledgeWorkerProcess() { }
    // 要求提供一个合成配置路径，使用 worker-crash-fixture 环境启动独立应用，取得知识工作器后输出就绪标记。
    public static void main(String[] args) {
        // 检查 `args.length != 1`；条件满足时拒绝当前输入或状态。
        if (args.length != 1) throw new IllegalArgumentException("One synthetic fixture configuration is required.");
        // 计算应用上下文（var）：`SpringApplication.run(SmartMallApplication.class, "--spring.config.location=classpath:/application.yml," + ar…`。
        var context = SpringApplication.run(SmartMallApplication.class,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "--spring.config.location=classpath:/application.yml," + args[0],
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "--spring.profiles.active=worker-crash-fixture");
        // 从当前应用上下文取得测试所需组件。
        context.getBean(KnowledgeIndexJobScheduler.class);
        // 向当前程序标准输出报告处理结果。
        System.out.println("SYNTHETIC_KNOWLEDGE_WORKER_READY");
    }
}
