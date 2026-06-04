package egov.scholarship.escholar.admin.service;

import egov.scholarship.escholar.admin.dto.AdminReportsOverviewResponse;
import egov.scholarship.escholar.admin.dto.AdminReportsOverviewResponse.Kpis;
import egov.scholarship.escholar.admin.dto.AdminReportsOverviewResponse.UserGrowthTrendPoint;
import egov.scholarship.escholar.auth.repository.UserRepository;
import egov.scholarship.escholar.shared.enums.DeleteStage;
import egov.scholarship.escholar.shared.enums.Role;
import egov.scholarship.escholar.shared.enums.Status;
import egov.scholarship.escholar.shared.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Computes date-filtered user registration KPIs and daily/monthly trends for admin reports.
 * Excludes archived, recently-deleted, and permanently-deleted accounts.
 */
@Service
@RequiredArgsConstructor
public class AdminReportsService {

    private static final long DAILY_MAX_DAYS = 45L;
    private static final DateTimeFormatter MONTH_LABEL_FMT = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US);
    private static final DateTimeFormatter DAY_LABEL_FMT = DateTimeFormatter.ofPattern("MMM d", Locale.US);
    private static final DateTimeFormatter FULL_DAY_LABEL_FMT = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);

    private final UserRepository userRepository;

    /** Builds registration and application metrics over the requested date range. */
    @Transactional(readOnly = true)
    public AdminReportsOverviewResponse getOverview(LocalDate requestedStartDate, LocalDate requestedEndDate) {
        LocalDate endDate = requestedEndDate != null ? requestedEndDate : LocalDate.now();
        LocalDate startDate = requestedStartDate != null
                ? requestedStartDate
                : endDate.minusMonths(5).withDayOfMonth(1);

        if (startDate.isAfter(endDate)) {
            throw new BadRequestException("Start date must not be after end date.");
        }

        long daysInclusive = ChronoUnit.DAYS.between(startDate, endDate) + 1;
        boolean monthly = daysInclusive > DAILY_MAX_DAYS;
        String granularity = monthly ? "MONTHLY" : "DAILY";
        String rangeLabel = monthly
                ? startDate.format(MONTH_LABEL_FMT) + " – " + endDate.format(MONTH_LABEL_FMT)
                : startDate.format(DAY_LABEL_FMT) + " – " + endDate.format(FULL_DAY_LABEL_FMT);

        LocalDateTime startAt = startDate.atStartOfDay();
        LocalDateTime endExclusive = endDate.plusDays(1).atStartOfDay();
        List<Role> targetRoles = List.of(Role.STUDENT, Role.PROVIDER);

        List<Object[]> registrations = userRepository.findActiveRegistrationTimestamps(
                targetRoles,
                DeleteStage.NONE,
                Status.ARCHIVE,
                startAt,
                endExclusive
        );
        long totalActiveUsers = userRepository.countActiveUsersByRoles(
                targetRoles,
                DeleteStage.NONE,
                Status.ACTIVE
        );

        Map<String, BucketAccumulator> buckets = initializeBuckets(startDate, endDate, monthly);

        long newStudents = 0L;
        long newProviders = 0L;
        for (Object[] row : registrations) {
            Role role = (Role) row[0];
            LocalDateTime createdAt = (LocalDateTime) row[1];
            BucketAccumulator bucket = buckets.get(resolveBucketKey(createdAt.toLocalDate(), monthly));
            if (role == Role.STUDENT) {
                newStudents++;
                if (bucket != null) bucket.students++;
            } else if (role == Role.PROVIDER) {
                newProviders++;
                if (bucket != null) bucket.providers++;
            }
        }

        List<UserGrowthTrendPoint> userGrowthTrend = new ArrayList<>(buckets.size());
        for (BucketAccumulator bucket : buckets.values()) {
            userGrowthTrend.add(new UserGrowthTrendPoint(
                    bucket.key,
                    bucket.label,
                    bucket.students,
                    bucket.providers,
                    bucket.students + bucket.providers
            ));
        }

        Kpis kpis = new Kpis(
                newStudents + newProviders,
                newStudents,
                newProviders,
                totalActiveUsers
        );

        return new AdminReportsOverviewResponse(
                startDate,
                endDate,
                granularity,
                rangeLabel,
                kpis,
                userGrowthTrend
        );
    }

    private static Map<String, BucketAccumulator> initializeBuckets(
            LocalDate startDate,
            LocalDate endDate,
            boolean monthly
    ) {
        Map<String, BucketAccumulator> buckets = new LinkedHashMap<>();
        if (monthly) {
            YearMonth cursor = YearMonth.from(startDate);
            YearMonth endYm = YearMonth.from(endDate);
            while (!cursor.isAfter(endYm)) {
                String key = cursor.toString();
                buckets.put(key, new BucketAccumulator(key, cursor.format(MONTH_LABEL_FMT)));
                cursor = cursor.plusMonths(1);
            }
        } else {
            LocalDate cursor = startDate;
            while (!cursor.isAfter(endDate)) {
                String key = cursor.toString();
                buckets.put(key, new BucketAccumulator(key, cursor.format(DAY_LABEL_FMT)));
                cursor = cursor.plusDays(1);
            }
        }
        return buckets;
    }

    private static String resolveBucketKey(LocalDate date, boolean monthly) {
        return monthly ? YearMonth.from(date).toString() : date.toString();
    }

    private static final class BucketAccumulator {
        final String key;
        final String label;
        long students;
        long providers;

        BucketAccumulator(String key, String label) {
            this.key = key;
            this.label = label;
        }
    }
}
