package com.example.smartmall.fulfillment.application;

import com.example.smartmall.fulfillment.domain.FulfillmentManagementAccess;
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
public class FulfillmentManagementAuthorization {
    private final FulfillmentManagementAccess access;
    private final CurrentPrincipalProvider principals;

    public FulfillmentManagementAuthorization(
            FulfillmentManagementAccess access, CurrentPrincipalProvider principals) {
        this.access=access;
        this.principals=principals;
    }

    public WarehouseAccessScope requireCurrentScope() {
        return requireScope(false);
    }

    public WarehouseAccessScope requireMockLogisticsScope() {
        return requireScope(true);
    }

    private WarehouseAccessScope requireScope(boolean mockLogistics) {
        long actor=principals.current().filter(p -> p.userId()>0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED,
                        "Authentication is required.")).userId();
        try {
            return (mockLogistics ? access.findMockLogisticsScope(actor)
                    : access.findCurrentScope(actor)).orElseThrow(this::denied);
        } catch (DataAccessException failure) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "Fulfillment authorization is temporarily unavailable.");
        }
    }

    public WarehouseAccessScope recheck(WarehouseAccessScope admitted) {
        return recheck(admitted,false);
    }

    public WarehouseAccessScope recheckMockLogistics(WarehouseAccessScope admitted) {
        return recheck(admitted,true);
    }

    private WarehouseAccessScope recheck(WarehouseAccessScope admitted,boolean mockLogistics) {
        WarehouseAccessScope current=requireScope(mockLogistics);
        if (!current.equals(admitted)) throw denied();
        return current;
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED,
                "Current fulfillment management permission is required.");
    }
}
