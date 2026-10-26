package com.example.smartmall.auth.infrastructure;

import com.example.smartmall.auth.domain.AuthorizationSnapshot;
import com.example.smartmall.auth.domain.RbacRepository;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class MybatisRbacRepository implements RbacRepository {

    private final RbacMapper mapper;

    public MybatisRbacRepository(RbacMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AuthorizationSnapshot> findActiveAuthorization(long userId) {
        List<RbacMapper.AuthorizationRow> rows = mapper.findActiveAuthorization(userId);
        if (rows.isEmpty()) {
            return Optional.empty();
        }

        RbacMapper.AuthorizationRow account = rows.getFirst();
        Set<String> roles = new LinkedHashSet<>();
        Set<String> permissions = new LinkedHashSet<>();
        for (RbacMapper.AuthorizationRow row : rows) {
            if (row.roleCode() != null) {
                roles.add(row.roleCode());
            }
            if (row.permissionCode() != null) {
                permissions.add(row.permissionCode());
            }
        }
        return Optional.of(new AuthorizationSnapshot(
                account.userId(), account.username(), roles, permissions));
    }
}
