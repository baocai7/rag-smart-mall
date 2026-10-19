package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.ProductIndexFailure;
import com.example.smartmall.search.domain.ProductOutboxClaim;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.*;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@ConditionalOnProperty(prefix = "smart-mall.search.product-worker", name = "enabled", havingValue = "true")
public class ProductOutboxJobExecutor {
    private static final Logger LOG = LoggerFactory.getLogger(ProductOutboxJobExecutor.class);
    private final ProductOutboxLeaseService leases;
    private final ProductOutboxWorkerService worker;
    private final ScheduledExecutorService scheduler;
    private final ProductOutboxWorkerProperties properties;
    private final Clock clock;

    public ProductOutboxJobExecutor(ProductOutboxLeaseService leases, ProductOutboxWorkerService worker,
            @Qualifier("productOutboxHeartbeatScheduler") ScheduledExecutorService scheduler,
            ProductOutboxWorkerProperties properties, Clock clock) {
        this.leases = leases;
        this.worker = worker;
        this.scheduler = scheduler;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.NEVER)
    public void execute(ProductOutboxClaim claim, String owner) {
        var monitor = new LeaseMonitor(claim, owner, Thread.currentThread());
        ScheduledFuture<?> heartbeat = null;
        try {
            heartbeat = scheduler.scheduleWithFixedDelay(monitor::tick, properties.heartbeatIntervalMs(),
                    properties.heartbeatIntervalMs(), TimeUnit.MILLISECONDS);
            monitor.check();
            var result = worker.process(claim, owner, monitor::check);
            LOG.info("product_outbox_job_finished jobId={} status={}", claim.jobId(), result.status());
        } catch (RuntimeException exception) {
            monitor.close();
            if (!monitor.lostLease && !Thread.currentThread().isInterrupted()) {
                ProductIndexFailure failure = monitor.timedOut
                        ? ProductIndexFailure.WORKER_TIMEOUT : ProductIndexFailure.INDEX_UNAVAILABLE;
                try {
                    leases.fail(claim, owner, failure);
                    LOG.warn("product_outbox_job_failed jobId={} code={}", claim.jobId(), failure.name());
                } catch (RuntimeException noLongerOwned) {
                    LOG.warn("product_outbox_job_failure_unconfirmed jobId={}", claim.jobId());
                }
            } else {
                LOG.warn("product_outbox_job_lease_lost jobId={}", claim.jobId());
            }
        } finally {
            monitor.close();
            if (heartbeat != null) heartbeat.cancel(false);
        }
    }

    private final class LeaseMonitor {
        private final ProductOutboxClaim claim;
        private final String owner;
        private final Thread workerThread;
        private final Instant deadline = clock.instant().plus(properties.maxRunTime());
        private boolean closed;
        private boolean interruptedByMonitor;
        private volatile boolean lostLease;
        private volatile boolean timedOut;

        LeaseMonitor(ProductOutboxClaim claim, String owner, Thread workerThread) {
            this.claim = claim; this.owner = owner; this.workerThread = workerThread;
        }

        synchronized void tick() {
            if (closed || lostLease || timedOut) return;
            try { renew(); }
            catch (RuntimeException exception) {
                interruptedByMonitor = true;
                workerThread.interrupt();
            }
        }

        synchronized void check() {
            if (lostLease || timedOut || workerThread.isInterrupted()) throw cancelled();
            renew();
        }

        private void renew() {
            if (!clock.instant().isBefore(deadline)) { timedOut = true; throw cancelled(); }
            try { leases.heartbeat(claim, owner); }
            catch (RuntimeException exception) { lostLease = true; throw cancelled(); }
        }

        private IllegalStateException cancelled() { return new IllegalStateException("Product worker lease or deadline ended."); }

        synchronized void close() {
            closed = true;
            if (interruptedByMonitor) { Thread.interrupted(); interruptedByMonitor = false; }
        }
    }
}
