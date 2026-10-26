package com.example.smartmall.knowledge.application;

import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
import com.example.smartmall.embedding.domain.EmbeddingUnavailableException;
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
import com.example.smartmall.shared.indexing.KnowledgeIndexReadAliasPort;
import com.example.smartmall.shared.error.RateLimitException;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Runs external work outside transactions, retaining a unique renewable lease throughout. */
@Service
@ConditionalOnProperty(prefix = "smart-mall.knowledge.index-worker", name = "enabled", havingValue = "true")
public class KnowledgeIndexJobExecutor {
    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeIndexJobExecutor.class);
    private final KnowledgeIndexJobWorkerService leases;
    private final KnowledgeParseWorkerService parser;
    private final KnowledgeEmbeddingWorkerService embeddings;
    private final KnowledgeIndexJobStageService stages;
    private final KnowledgeIndexJobCompletionService completion;
    private final KnowledgeIndexReadAliasPort alias;
    private final ScheduledExecutorService heartbeatScheduler;
    private final KnowledgeIndexWorkerProperties properties;
    private final Clock clock;

    public KnowledgeIndexJobExecutor(KnowledgeIndexJobWorkerService leases,
            KnowledgeParseWorkerService parser, KnowledgeEmbeddingWorkerService embeddings,
            KnowledgeIndexJobStageService stages, KnowledgeIndexJobCompletionService completion,
            KnowledgeIndexReadAliasPort alias,
            @Qualifier("knowledgeIndexHeartbeatScheduler") ScheduledExecutorService heartbeatScheduler,
            KnowledgeIndexWorkerProperties properties, Clock clock) {
        this.leases = leases;
        this.parser = parser;
        this.embeddings = embeddings;
        this.stages = stages;
        this.completion = completion;
        this.alias = alias;
        this.heartbeatScheduler = heartbeatScheduler;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.NEVER)
    public void execute(KnowledgeIndexJobClaim claim, String workerId) {
        var monitor = new LeaseMonitor(claim, workerId, Thread.currentThread());
        var heartbeat = heartbeatScheduler.scheduleWithFixedDelay(monitor::tick,
                properties.heartbeatIntervalMs(), properties.heartbeatIntervalMs(), TimeUnit.MILLISECONDS);
        try {
            monitor.check();
            var current = claim;
            if (claim.stage() == KnowledgeIndexStage.PENDING || claim.stage() == KnowledgeIndexStage.PARSE) {
                var parsed = parser.process(claim, workerId);
                if (!"INDEXING".equals(parsed.versionStatus())) {
                    return; // Parse failure/review already recorded its own terminal state.
                }
                current = new KnowledgeIndexJobClaim(claim.id(), claim.jobNo(), claim.versionId(),
                        KnowledgeIndexStage.SPLIT, claim.retryCount(), claim.leaseUntil());
            }
            monitor.check();
            var result = embeddings.process(current, workerId, monitor::check);
            monitor.check();
            if (result.stage() == KnowledgeIndexStage.VERIFY) {
                stages.advance(claim.id(), workerId, KnowledgeIndexStage.VERIFY,
                        KnowledgeIndexStage.SWITCH_ALIAS, 95);
            } else if (result.stage() != KnowledgeIndexStage.SWITCH_ALIAS) {
                throw new IllegalStateException("Knowledge indexing did not reach verification.");
            }
            int indexVersion = alias.ensureReadable(result.physicalIndex());
            monitor.check();
            completion.succeed(claim, workerId, indexVersion);
            LOG.info("knowledge_index_job_succeeded jobId={} versionId={} chunks={}",
                    claim.id(), claim.versionId(), result.chunkCount());
        } catch (RuntimeException exception) {
            monitor.close();
            boolean dependencyUnavailable = exception instanceof EmbeddingUnavailableException
                    || exception instanceof ApiException apiException
                    && apiException.errorCode() == ErrorCode.DEPENDENCY_UNAVAILABLE;
            String code = monitor.timedOut ? "KNOWLEDGE_INDEX_TIMEOUT"
                    : exception instanceof RateLimitException ? "MODEL_DAILY_CALL_LIMIT"
                    : exception instanceof EmbeddingQuotaExhaustedException ? "MODEL_QUOTA_EXHAUSTED"
                    : exception instanceof EmbeddingDimensionMismatchException ? "EMBEDDING_DIMENSION_MISMATCH"
                    : exception instanceof EmbeddingUnavailableException ? "EMBEDDING_UNAVAILABLE"
                    : dependencyUnavailable ? "KNOWLEDGE_DEPENDENCY_UNAVAILABLE"
                    : "KNOWLEDGE_INDEX_FAILED";
            if (!monitor.lostLease) {
                // Clear only the interrupt sent by our monitor before attempting JDBC cleanup.
                monitor.clearOwnInterrupt();
                boolean recorded = dependencyUnavailable && !monitor.timedOut
                        ? completion.retryAfterDependencyFailure(claim, workerId, code)
                        : completion.fail(claim, workerId, code);
                LOG.warn("knowledge_index_job_failed jobId={} errorCode={} recorded={}", claim.id(), code, recorded);
            } else {
                LOG.warn("knowledge_index_job_lease_lost jobId={}", claim.id());
            }
        } finally {
            monitor.close();
            heartbeat.cancel(false);
        }
    }

    private final class LeaseMonitor {
        private final KnowledgeIndexJobClaim claim;
        private final String workerId;
        private final Thread worker;
        private final Instant deadline = clock.instant().plus(properties.maxRunTime());
        private boolean closed;
        private volatile boolean lostLease;
        private volatile boolean timedOut;
        private boolean interruptedByMonitor;

        private LeaseMonitor(KnowledgeIndexJobClaim claim, String workerId, Thread worker) {
            this.claim = claim;
            this.workerId = workerId;
            this.worker = worker;
        }

        synchronized void tick() {
            if (closed) return;
            try {
                renew();
            } catch (RuntimeException exception) {
                if (!timedOut) lostLease = true;
                interruptedByMonitor = true;
                worker.interrupt();
            }
        }

        synchronized void check() {
            if (lostLease || timedOut || worker.isInterrupted()) {
                throw new IllegalStateException("Knowledge indexing was cancelled or its lease was lost.");
            }
            renew();
        }

        private void renew() {
            if (!clock.instant().isBefore(deadline)) {
                timedOut = true;
                throw new IllegalStateException("Knowledge indexing exceeded its time limit.");
            }
            try {
                leases.heartbeat(claim.id(), workerId);
            } catch (RuntimeException exception) {
                lostLease = true;
                throw exception;
            }
        }

        synchronized void clearOwnInterrupt() {
            if (interruptedByMonitor) {
                Thread.interrupted();
                interruptedByMonitor = false;
            }
        }

        synchronized void close() {
            closed = true;
            clearOwnInterrupt();
        }
    }
}
