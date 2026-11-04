package com.example.smartmall.auth.application;

import com.example.smartmall.auth.domain.AuthMeRepository;
import com.example.smartmall.auth.domain.AuthMeRepository.AuthMeRecord;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthMeService {

    private final AuthMeRepository repository;
    private final CurrentPrincipalProvider principals;

    public AuthMeService(AuthMeRepository repository, CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.principals = principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    public AuthUserView current() {
        try {
            long actor = authorize();
            AuthMeRecord me = repository.findActiveMe(actor).orElse(null);
            if (me == null) {
                recheck(actor);
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Current user was not found.");
            }
            recheck(actor);
            CurrentPrincipal principal = principals.current()
                    .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."));
            return new AuthUserView(
                    me.id(),
                    me.username(),
                    principal.roles().stream().sorted().toList(),
                    principal.permissions().stream().sorted().toList());
        } catch (DataAccessException | TransactionException exception) {
            throw unavailable();
        }
    }

    private long authorize() {
        long actor = principals.current().filter(principal -> principal.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            if (!repository.canReadCatalog(actor)) {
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
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog read permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Current user is currently unavailable.");
    }

    public record AuthUserView(long id, String username, List<String> roles, List<String> permissions) {
        public AuthUserView {
            roles = List.copyOf(roles);
            permissions = List.copyOf(permissions);
        }
    }
}
