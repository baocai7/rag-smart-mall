package com.example.smartmall.admin.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminHealthService {
    private final AdminHealthSnapshotPort port;
    private final CurrentPrincipalProvider principals;

    public AdminHealthService(AdminHealthSnapshotPort port, CurrentPrincipalProvider principals) {
        this.port = port;
        this.principals = principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public Bundle read() {
        try {
            long actor = authorize();
            AdminHealthSnapshotPort.AdminHealthSnapshot snapshot = port.snapshot();
            AdminHealthSnapshotPort.AdminTaskSnapshot tasks = port.taskSnapshot();
            if (tasks == null) {
                tasks = new AdminHealthSnapshotPort.AdminTaskSnapshot(List.of(), List.of());
            }
            recheck(actor);
            return new Bundle(snapshot, tasks);
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        if (!port.mayRead(actor)) {
            throw denied();
        }
        return actor;
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current platform health permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Platform health is currently unavailable.");
    }

    public record Bundle(AdminHealthSnapshotPort.AdminHealthSnapshot snapshot,
            AdminHealthSnapshotPort.AdminTaskSnapshot tasks) {
    }
}
