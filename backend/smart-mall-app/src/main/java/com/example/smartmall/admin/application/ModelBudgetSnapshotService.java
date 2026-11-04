package com.example.smartmall.admin.application;

import com.example.smartmall.admin.domain.ModelBudgetSettingsRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.model.ModelCallBudgetSnapshot;
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ModelBudgetSnapshotService {
    private final ModelCallBudgetStatusPort status;
    private final ModelBudgetSettingsRepository repository;
    private final CurrentPrincipalProvider principals;

    public ModelBudgetSnapshotService(
            ModelCallBudgetStatusPort status,
            ModelBudgetSettingsRepository repository,
            CurrentPrincipalProvider principals) {
        this.status = status;
        this.repository = repository;
        this.principals = principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public ModelCallBudgetSnapshot read() {
        try {
            long actor = authorize();
            ModelCallBudgetSnapshot snapshot = status.snapshot();
            recheck(actor);
            return snapshot;
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            if (!repository.mayManage(actor)) {
                throw denied();
            }
            return actor;
        } catch (DataAccessException exception) {
            throw unavailable();
        }
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current platform configuration permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Model budget status is currently unavailable.");
    }
}
