package com.example.smartmall.auth.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;

public final class InvalidCredentialsException extends ApiException {

    private static final long serialVersionUID = 1L;

    public InvalidCredentialsException() {
        super(ErrorCode.UNAUTHORIZED, "Account or password is incorrect.");
    }
}
