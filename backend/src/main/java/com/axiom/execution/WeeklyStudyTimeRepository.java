package com.axiom.execution;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

import org.springframework.stereotype.Repository;

import com.axiom.userdata.UserScopedJdbc;

/** Reads the user's timezone and the curriculum with its own SQL, not the other modules (ADR-0001). */
@Repository
class WeeklyStudyTimeRepository {

    private final UserScopedJdbc jdbc;
    private final Clock clock;

    WeeklyStudyTimeRepository(UserScopedJdbc jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** The current week, from Monday to Sunday. A session belongs, whole, to the week in which it was finished. */
    WeeklyStudyTime findCurrentWeek() {
        // Java computes the limits because it validated the timezone: Postgres reads offsets such as "UTC+3" inverted.
        ZoneId zone = ZoneId.of(findTimezone());
        LocalDate monday = LocalDate.ofInstant(clock.instant(), zone)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Totals totals = jdbc.sql("""
                        select coalesce(sum(s.accumulated_ms), 0)::bigint as total_ms,
                               coalesce(sum(s.accumulated_ms) filter (where lt.kind = 'TECHNICAL'), 0)::bigint
                                   as technical_ms,
                               coalesce(sum(s.accumulated_ms) filter (where lt.kind = 'ENGLISH'), 0)::bigint
                                   as english_ms
                        from study_sessions s
                        join topics t on t.id = s.topic_id
                        join modules m on m.id = t.module_id
                        join skills sk on sk.id = m.skill_id
                        join learning_tracks lt on lt.id = sk.learning_track_id
                        where s.user_id = :currentUserId and s.status = 'COMPLETED'
                          and s.ended_at >= :start and s.ended_at < :end""")
                .param("start", startOfDay(monday, zone)).param("end", startOfDay(monday.plusWeeks(1), zone))
                .query(Totals.class).single();
        return new WeeklyStudyTime(monday, monday.plusDays(6), zone.getId(), totals.totalMs() / 1000,
                totals.technicalMs() / 1000, totals.englishMs() / 1000);
    }

    private String findTimezone() {
        return jdbc.sql("""
                        select timezone from (select id as user_id, timezone from users) u
                        where user_id = :currentUserId""")
                .query(String.class).single();
    }

    private static OffsetDateTime startOfDay(LocalDate date, ZoneId zone) {
        return date.atStartOfDay(zone).toOffsetDateTime();
    }

    record Totals(long totalMs, long technicalMs, long englishMs) {
    }
}
