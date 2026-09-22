package com.example.smartmall.auth.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthWorkflowService {

    private final UserRegistrationService registrationService;
    private final UserLoginService loginService;
    private final AuthSessionService sessionService;

    public AuthWorkflowService(
            UserRegistrationService registrationService,
            UserLoginService loginService,
            AuthSessionService sessionService) {
        this.registrationService = registrationService;
        this.loginService = loginService;
        this.sessionService = sessionService;
    }

    @Transactional
    public IssuedAuthSession register(
            RegisterUserCommand command,
            String clientAddress,
            String userAgent) {
        RegisteredUser user = registrationService.register(command);
        return sessionService.issue(
                new AuthenticatedUser(user.id(), user.username(), user.roles()),
                clientAddress,
                userAgent);
    }

    @Transactional(noRollbackFor = InvalidCredentialsException.class)
    public IssuedAuthSession login(
            LoginUserCommand command,
            String userAgent) {
        AuthenticatedUser user = loginService.login(command);
        return sessionService.issue(user, command.clientAddress(), userAgent);
    }
}
