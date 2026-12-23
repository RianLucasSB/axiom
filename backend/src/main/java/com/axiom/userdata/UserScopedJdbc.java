package com.axiom.userdata;

import java.util.regex.Pattern;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The way to read and write tables that belong to a user, i.e. that have a {@code user_id} column. Every statement must
 * be limited to {@code :currentUserId}, which is always the user of the current request: a statement that forgets it is
 * rejected before reaching the database, and callers cannot supply another value.
 *
 * <pre>{@code
 * jdbc.sql("select id, title from goals where id = :id and user_id = :currentUserId")
 *         .param("id", id).query(Goal.class).optional();
 * }</pre>
 *
 * <p>This catches a forgotten scope, not a wrong one: it does not parse SQL, so {@code or} conditions and joins between
 * two user tables still need care.
 */
@Component
public class UserScopedJdbc {

    private static final String PARAM = "currentUserId";

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.DOTALL;
    private static final Pattern COMMENT = Pattern.compile("--[^\\n]*|/\\*.*?\\*/", FLAGS);
    /** After {@code where} or {@code on}, so that {@code set user_id = :currentUserId} does not count as a filter. */
    private static final Pattern FILTER =
            Pattern.compile("\\b(where|on)\\b.*\\buser_id\\s*=\\s*:" + PARAM + "\\b", FLAGS);
    private static final Pattern INSERT =
            Pattern.compile("\\s*insert\\s+into\\s+[^(]+\\([^)]*\\buser_id\\b[^)]*\\)\\s*values\\b.*:" + PARAM + "\\b.*",
                    FLAGS);

    private final JdbcClient jdbc;
    private final CurrentUser currentUser;

    UserScopedJdbc(JdbcClient jdbc, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
    }

    /**
     * Starts a statement with {@code :currentUserId} already bound.
     *
     * @throws IllegalArgumentException if the SQL neither filters by {@code user_id = :currentUserId} nor is an
     * {@code insert ... values} that sets {@code user_id} from {@code :currentUserId}
     */
    public Statement sql(String sql) {
        requireScope(sql);
        return new Statement(jdbc.sql(sql).param(PARAM, currentUser.id()));
    }

    static void requireScope(String sql) {
        String code = COMMENT.matcher(sql).replaceAll(" ");
        if (!FILTER.matcher(code).find() && !INSERT.matcher(code).matches()) {
            throw new IllegalArgumentException("SQL not limited to the current user; filter by \"user_id = :" + PARAM
                    + "\" or insert it into user_id: " + sql);
        }
    }

    /** The subset of {@link JdbcClient.StatementSpec} that cannot rebind the current user. */
    public static final class Statement {

        private final JdbcClient.StatementSpec spec;

        private Statement(JdbcClient.StatementSpec spec) {
            this.spec = spec;
        }

        public Statement param(String name, Object value) {
            if (PARAM.equals(name)) {
                throw new IllegalArgumentException(":" + PARAM + " is always the user of the request");
            }
            spec.param(name, value);
            return this;
        }

        public <T> JdbcClient.MappedQuerySpec<T> query(RowMapper<T> mapper) {
            return spec.query(mapper);
        }

        /** Maps to a record, with {@code snake_case} columns to {@code camelCase} components, or to a single value. */
        public <T> JdbcClient.MappedQuerySpec<T> query(Class<T> type) {
            return spec.query(type);
        }

        /** Returns the affected rows. Zero means the row does not exist or belongs to someone else: answer 404. */
        public int update() {
            return spec.update();
        }
    }
}
