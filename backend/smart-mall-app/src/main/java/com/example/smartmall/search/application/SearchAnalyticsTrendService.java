package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.SearchAnalyticsTrendPoint;
import com.example.smartmall.search.domain.SearchAnalyticsTrendRepository;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SearchAnalyticsTrendService {
    private static final int MAX_RANGE_DAYS = 90;
    private final SearchAnalyticsTrendRepository repository;
    private final CurrentPrincipalProvider principals;

    public SearchAnalyticsTrendService(SearchAnalyticsTrendRepository repository,
            CurrentPrincipalProvider principals) {
        this.repository = repository;
        this.principals = principals;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 5)
    public List<SearchAnalyticsTrendPoint> daily(String fromValue, String toValue) {
        LocalDate from = parseDate(fromValue, "from");
        LocalDate to = parseDate(toValue, "to");
        if (from.isAfter(to) || from.plusDays(MAX_RANGE_DAYS - 1L).isBefore(to)) {
            throw validation("from and to must define an inclusive range of at most 90 days.");
        }
        try {
            long actor = authorize();
            Map<LocalDate, SearchAnalyticsTrendPoint> byDate = new HashMap<>();
            for (SearchAnalyticsTrendPoint point : repository.findDailyTrends(from, to)) {
                byDate.put(point.date(), point);
            }
            List<SearchAnalyticsTrendPoint> result = new ArrayList<>();
            for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
                result.add(byDate.getOrDefault(date, new SearchAnalyticsTrendPoint(date, 0, 0, 0, 0, 0)));
            }
            recheck(actor);
            return List.copyOf(result);
        } catch (DataAccessException | TransactionException e) {
            throw unavailable();
        }
    }

    private void recheck(long actor) {
        if (authorize() != actor) {
            throw denied();
        }
    }

    private long authorize() {
        long actor = principals.current().filter(p -> p.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.")).userId();
        if (!repository.mayManage(actor)) {
            throw denied();
        }
        return actor;
    }

    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog permission is required.");
    }

    private ApiException unavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Search analytics are currently unavailable.");
    }

    private LocalDate parseDate(String value, String field) {
        if (value == null || value.isBlank()) {
            throw validation(field + " is required and must be an ISO-8601 date.");
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException exception) {
            throw validation(field + " must be an ISO-8601 date.");
        }
    }

    private ApiException validation(String message) {
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
