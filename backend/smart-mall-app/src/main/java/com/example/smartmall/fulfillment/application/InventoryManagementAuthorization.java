package com.example.smartmall.fulfillment.application;

import com.example.smartmall.fulfillment.domain.InventoryManagementAccess;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

@Service
public class InventoryManagementAuthorization {
    private final InventoryManagementAccess access;
    private final CurrentPrincipalProvider principals;

    public InventoryManagementAuthorization(
            InventoryManagementAccess access, CurrentPrincipalProvider principals) {
        this.access = access;
        this.principals = principals;
    }

    public WarehouseAccessScope requireCurrentScope() {
        long userId = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(
                        ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        try {
            return access.findCurrentScope(userId).orElseThrow(this::denied);
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    public WarehouseAccessScope recheck(WarehouseAccessScope admitted) {
        WarehouseAccessScope current = requireCurrentScope();
        if (!current.equals(admitted)) {
            throw denied();
        }
        return current;
    }

    static ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Inventory management is currently unavailable.");
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED,
                "Current inventory management permission is required.");
    }
}
