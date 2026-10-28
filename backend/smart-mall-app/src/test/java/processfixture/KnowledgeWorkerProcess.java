package processfixture;

import com.example.smartmall.SmartMallApplication;
import com.example.smartmall.knowledge.application.KnowledgeIndexJobScheduler;
import org.springframework.boot.SpringApplication;

/** Runs with production classes/dependencies and this class only, without the test classpath. */
public final class KnowledgeWorkerProcess {
    private KnowledgeWorkerProcess() { }
    public static void main(String[] args) {
        if (args.length != 1) throw new IllegalArgumentException("One synthetic fixture configuration is required.");
        var context = SpringApplication.run(SmartMallApplication.class,
                "--spring.config.location=classpath:/application.yml," + args[0],
                "--spring.profiles.active=worker-crash-fixture");
        context.getBean(KnowledgeIndexJobScheduler.class);
        System.out.println("SYNTHETIC_KNOWLEDGE_WORKER_READY");
    }
}
