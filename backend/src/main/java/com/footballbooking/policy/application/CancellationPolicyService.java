package com.footballbooking.policy.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.application.OnlineBookingCancellationPolicyGate;
import com.footballbooking.booking.domain.*;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.policy.api.CancellationPolicyDocument;
import com.footballbooking.policy.api.CancellationPolicyDocument.Tier;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import tools.jackson.databind.ObjectMapper;

@Service
public class CancellationPolicyService implements OnlineBookingCancellationPolicyGate {
    private final JdbcTemplate jdbc;
    private final StadiumRepository stadiums;
    private final CurrentUserProvider currentUser;
    private final ObjectMapper mapper;
    private final Clock clock;

    public CancellationPolicyService(JdbcTemplate jdbc, StadiumRepository stadiums,
            CurrentUserProvider currentUser, ObjectMapper mapper, Clock clock) {
        this.jdbc = jdbc;
        this.stadiums = stadiums;
        this.currentUser = currentUser;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CancellationPolicyDocument getMine(Long stadiumId) {
        stadiums.findByIdAndOwnerId(stadiumId, currentUser.requireUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Stadium not found"));
        return latest(stadiumId);
    }

    @Transactional
    public CancellationPolicyDocument updateMine(Long stadiumId, CancellationPolicyDocument.Update request) {
        Long ownerId = currentUser.requireUserId();
        // Only policy writers lock the stadium. Booking readers select one immutable committed row;
        // they never acquire a stadium lock after the occupancy/field locks.
        stadiums.findByIdForUpdate(stadiumId)
                .filter(s -> s.getOwner().getId().equals(ownerId))
                .orElseThrow(() -> new ResourceNotFoundException("Stadium not found"));
        List<Tier> tiers = validate(request.tiers());
        Long version = jdbc.queryForObject(
                "SELECT coalesce(max(version), 0) + 1 FROM stadium_cancellation_policies WHERE stadium_id = ?",
                Long.class, stadiumId);
        jdbc.update("""
                INSERT INTO stadium_cancellation_policies(stadium_id, version, created_by, created_at, tiers)
                VALUES (?, ?, ?, ?, ?::jsonb)
                """, stadiumId, version, ownerId, Timestamp.from(clock.instant()), mapper.writeValueAsString(tiers));
        return latest(stadiumId);
    }

    private CancellationPolicyDocument latest(Long stadiumId) {
        var rows = jdbc.query("""
                SELECT id, stadium_id, version, created_at, tiers::text FROM stadium_cancellation_policies
                WHERE stadium_id = ? ORDER BY version DESC LIMIT 1
                """, (rs, row) -> new CancellationPolicyDocument(rs.getLong(1), rs.getLong(2), rs.getLong(3),
                        rs.getTimestamp(4).toInstant(),
                        List.of(mapper.readValue(rs.getString(5), Tier[].class))), stadiumId);
        if (rows.isEmpty()) {
            throw new BusinessException("CANCELLATION_POLICY_REQUIRED",
                    "Configure a cancellation policy for this stadium before creating a booking", HttpStatus.CONFLICT);
        }
        return rows.getFirst();
    }

    public static List<Tier> validate(List<Tier> input) {
        if (input == null || input.isEmpty() || input.size() > 100 || input.stream().anyMatch(t ->
                t == null || t.cutoffMinutes() == null || t.cutoffMinutes() < 0
                || t.refundPercentage() == null || t.refundPercentage().signum() < 0
                || t.refundPercentage().compareTo(new java.math.BigDecimal("100")) > 0
                || t.refundPercentage().stripTrailingZeros().scale() > 2)) {
            throw invalid();
        }
        var sorted = input.stream().sorted(Comparator.comparing(Tier::cutoffMinutes)).toList();
        if (sorted.getFirst().cutoffMinutes() != 0) throw invalid();
        for (int i = 1; i < sorted.size(); i++) {
            if (sorted.get(i).cutoffMinutes().equals(sorted.get(i - 1).cutoffMinutes())
                    || sorted.get(i).refundPercentage().compareTo(sorted.get(i - 1).refundPercentage()) < 0) {
                throw invalid();
            }
        }
        return sorted;
    }

    private static BusinessException invalid() {
        return new BusinessException("CANCELLATION_POLICY_INVALID",
                "Policy requires unique nonnegative cutoffs including 0 and nondecreasing refund percentages (0–100)",
                HttpStatus.BAD_REQUEST);
    }

    @Override
    @Transactional(readOnly = true)
    public ProvenancedCancellationPolicySnapshot requireValidSnapshot(Stadium stadium) {
        var policy = latest(stadium.getId());
        final List<Tier> tiers;
        try {
            tiers = validate(policy.tiers());
        } catch (BusinessException invalid) {
            throw new BusinessException("CANCELLATION_POLICY_INVALID", "Stored stadium policy is invalid", HttpStatus.CONFLICT);
        }
        return ProvenancedCancellationPolicySnapshot.nativeSnapshot(new CancellationPolicySnapshot(
                1, policy.id(), policy.version(), tiers.stream().map(t ->
                        CancellationPolicyTierSnapshot.of(t.cutoffMinutes(), t.refundPercentage())).toList()));
    }
}
