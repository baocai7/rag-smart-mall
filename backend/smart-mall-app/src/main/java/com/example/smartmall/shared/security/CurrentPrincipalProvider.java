package com.example.smartmall.shared.security;

import java.util.Optional;

public interface CurrentPrincipalProvider {

    Optional<CurrentPrincipal> current();
}
