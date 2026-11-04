package com.example.smartmall.admin.application;

import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipal;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Fixed, sanitized B01 health projection. Model configuration is never a provider-health assertion. */
@Service
public class DashboardHealthService {
    private static final Set<String> HEALTH_CODES=Set.of("UP","DOWN","OUT_OF_SERVICE","UNKNOWN");
    private static final Map<String,String> COMPONENTS=Map.of(
            "database","db","redis","redis","search","elasticsearch","objectStorage","minio");
    private final AdminHealthSnapshotPort health;
    private final Clock clock;
    private final CurrentPrincipalProvider principals;
    public DashboardHealthService(AdminHealthSnapshotPort health,Clock clock,
            CurrentPrincipalProvider principals) {
        this.health=health;this.clock=clock;this.principals=principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public Snapshot read(CurrentPrincipal actor) {
        if(actor==null || actor.userId()<=0) throw new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.");
        if(!actor.roles().contains("PLATFORM_ADMIN") || !actor.hasPermission("health:read")) {
            throw new ApiException(ErrorCode.ACCESS_DENIED,"Platform health access is required.");
        }
        try {
            long authorized = authorize(actor);
            AdminHealthSnapshotPort.AdminHealthSnapshot source;
            try { source=health.snapshot(); }
            catch (DataAccessException | TransactionException e) { throw e; }
            catch (RuntimeException ex) { return unavailable(); }
            if(source==null) return unavailable();
            var components=new LinkedHashMap<String,String>();
            COMPONENTS.forEach((name,key)->components.put(name,code(source.components()==null?null:source.components().get(key))));
            String application=code(source.status());
            String overall=aggregate(application,components);
            var models=new LinkedHashMap<String,ModelConfiguration>();
            for(String name:java.util.List.of("chat","embedding")) {
                var model=source.models()==null?null:source.models().get(name);
                String status=model==null?"UNKNOWN":configurationCode(model.status());
                models.put(name,new ModelConfiguration(status,"NOT_PROBED"));
            }
            boolean degraded=!overall.equals("UP") || models.values().stream().anyMatch(m->!m.configuration().equals("CONFIGURED"));
            Snapshot result=new Snapshot(clock.instant(),overall,application,degraded,Map.copyOf(components),Map.copyOf(models),null);
            recheck(authorized);
            return result;
        } catch (DataAccessException | TransactionException e) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Dashboard health is currently unavailable.");
        }
    }
    private long authorize(CurrentPrincipal actor) {
        long current = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        if (current != actor.userId() || !health.mayRead(current)) {
            throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform health permission is required.");
        }
        return current;
    }
    private void recheck(long actor) {
        long current = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        if (current != actor || !health.mayRead(current)) {
            throw new ApiException(ErrorCode.ACCESS_DENIED,"Current platform health permission is required.");
        }
    }
    private Snapshot unavailable() {
        var components=new LinkedHashMap<String,String>();COMPONENTS.keySet().forEach(key->components.put(key,"UNAVAILABLE"));
        var unknown=new ModelConfiguration("UNKNOWN","NOT_PROBED");
        return new Snapshot(clock.instant(),"UNAVAILABLE","UNAVAILABLE",true,Map.copyOf(components),
                Map.of("chat",unknown,"embedding",unknown),ErrorCode.DEPENDENCY_UNAVAILABLE.code());
    }
    private static String code(String value) { return HEALTH_CODES.contains(value==null?"":value)?value:"UNKNOWN"; }
    private static String configurationCode(String value) {
        return "CONFIGURED".equals(value)?"CONFIGURED":"NOT_CONFIGURED".equals(value)?"NOT_CONFIGURED":"UNKNOWN";
    }
    private static String aggregate(String application,Map<String,String> components) {
        if(application.equals("DOWN") || components.containsValue("DOWN")) return "DOWN";
        if(application.equals("OUT_OF_SERVICE") || components.containsValue("OUT_OF_SERVICE")) return "OUT_OF_SERVICE";
        if(!application.equals("UP") || components.containsValue("UNKNOWN")) return "UNKNOWN";
        return "UP";
    }
    public record Snapshot(Instant checkedAt,String status,String applicationStatus,boolean degraded,
            Map<String,String> infrastructure,Map<String,ModelConfiguration> models,String errorCode) { }
    public record ModelConfiguration(String configuration,String probeStatus) { }
}
