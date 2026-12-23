package com.axiom.identity;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class UserRepository {

    private static final String SELECT_USER = "select u.id, u.email, u.name, u.timezone, u.created_at from users u ";

    private final JdbcClient jdbc;

    UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<User> findById(UUID id) {
        return jdbc.sql(SELECT_USER + "where u.id = :id").param("id", id).query(UserRepository::mapUser).optional();
    }

    Optional<User> findByEmail(String email) {
        return jdbc.sql(SELECT_USER + "where lower(u.email) = lower(:email)")
                .param("email", email).query(UserRepository::mapUser).optional();
    }

    Optional<User> findByGoogleSubject(String subject) {
        return jdbc.sql(SELECT_USER + "join login_identities i on i.user_id = u.id where i.google_subject = :subject")
                .param("subject", subject).query(UserRepository::mapUser).optional();
    }

    Optional<String> findPasswordHash(UUID userId) {
        return jdbc.sql("select password_hash from login_identities where user_id = :id and auth_method = 'password'")
                .param("id", userId).query(String.class).optional();
    }

    List<String> findAuthMethods(UUID userId) {
        return jdbc.sql("select auth_method from login_identities where user_id = :id order by auth_method")
                .param("id", userId).query(String.class).list();
    }

    UserPreference findPreference(UUID userId) {
        return jdbc.sql("""
                        select study_window_start, study_window_end, weekly_hours_target
                        from user_preferences where user_id = :id""")
                .param("id", userId)
                .query((rs, row) -> new UserPreference(
                        rs.getObject("study_window_start", LocalTime.class),
                        rs.getObject("study_window_end", LocalTime.class),
                        rs.getBigDecimal("weekly_hours_target")))
                .single();
    }

    @Transactional
    User createWithPassword(String email, String name, String timezone, String passwordHash) {
        User user = create(email, name, timezone);
        jdbc.sql("insert into login_identities (user_id, auth_method, password_hash) values (:id, 'password', :hash)")
                .param("id", user.id()).param("hash", passwordHash).update();
        return user;
    }

    @Transactional
    User createWithGoogle(String email, String name, String timezone, String subject) {
        User user = create(email, name, timezone);
        addGoogleIdentity(user.id(), subject);
        return user;
    }

    void addGoogleIdentity(UUID userId, String subject) {
        jdbc.sql("insert into login_identities (user_id, auth_method, google_subject) values (:id, 'google', :subject)")
                .param("id", userId).param("subject", subject).update();
    }

    /** Replaces the password and revokes every session of the user (ADR-0004). False if there is no password. */
    @Transactional
    boolean replacePassword(UUID userId, String passwordHash) {
        int updated = jdbc.sql("""
                        update login_identities set password_hash = :hash
                        where user_id = :id and auth_method = 'password'""")
                .param("id", userId).param("hash", passwordHash).update();
        jdbc.sql("delete from spring_session where principal_name = :name")
                .param("name", userId.toString()).update();
        return updated == 1;
    }

    private User create(String email, String name, String timezone) {
        User user = jdbc.sql("""
                        insert into users (email, name, timezone) values (:email, :name, :timezone)
                        returning id, email, name, timezone, created_at""")
                .param("email", email).param("name", name).param("timezone", timezone)
                .query(UserRepository::mapUser).single();
        jdbc.sql("insert into user_preferences (user_id) values (:id)").param("id", user.id()).update();
        return user;
    }

    private static User mapUser(ResultSet rs, int row) throws SQLException {
        return new User(rs.getObject("id", UUID.class), rs.getString("email"), rs.getString("name"),
                rs.getString("timezone"), rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
