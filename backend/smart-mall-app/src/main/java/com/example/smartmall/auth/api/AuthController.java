package com.example.smartmall.auth.api;

import com.example.smartmall.auth.application.RegisterUserCommand;
import com.example.smartmall.auth.application.RegisteredUser;
import com.example.smartmall.auth.application.UserRegistrationService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.api.ApiResponse;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/auth")
public class AuthController {

    private final UserRegistrationService registrationService;

    public AuthController(UserRegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<RegistrationResponse>> register(
            @Valid @RequestBody RegisterRequest request) {
        RegisteredUser registeredUser = registrationService.register(new RegisterUserCommand(
                request.username(), request.phone(), request.password()));
        return ResponseEntity
                .created(URI.create(ApiPaths.BASE + "/users/me"))
                .body(ApiResponse.ok(RegistrationResponse.from(registeredUser)));
    }
}
