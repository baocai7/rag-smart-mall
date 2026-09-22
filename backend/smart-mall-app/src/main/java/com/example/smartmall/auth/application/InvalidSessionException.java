package com.example.smartmall.auth.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;

public final class InvalidSessionException extends ApiException {

    private static final long serialVersionUID = 1L;
    private static final String MESSAGE = "Session is invalid or expired.";

    public InvalidSessionException() {
        super(ErrorCode.UNAUTHORIZED, MESSAGE);
    }
}
