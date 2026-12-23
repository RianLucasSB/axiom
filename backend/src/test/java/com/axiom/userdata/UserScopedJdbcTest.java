package com.axiom.userdata;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Forgetting the scope is an error of the API, before any SQL runs. */
class UserScopedJdbcTest {

    final JdbcClient client = mock(JdbcClient.class);
    final UserScopedJdbc jdbc = new UserScopedJdbc(client, UUID::randomUUID);

    @ParameterizedTest
    @ValueSource(strings = {
            "select * from goals",
            "select * from goals where id = :id",
            "select * from goals where user_id = :userId",
            "select * from goals where user_id <> :currentUserId",
            "select * from goals where id = :id -- and user_id = :currentUserId",
            "select * from goals where id = :id /* and user_id = :currentUserId */",
            "select :currentUserId, g.* from goals g where g.id = :id",
            "update goals set title = :title where id = :id",
            "update goals set user_id = :currentUserId where id = :id",
            "delete from goals where id = :id",
            "insert into goals (title) values (:title)",
            "insert into goals (user_id, title) values (:userId, :title)",
            "insert into goals (user_id, title) select user_id, title from goals where id = :id"
    })
    void unscopedSqlIsRejected(String sql) {
        assertThatThrownBy(() -> jdbc.sql(sql)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not limited to the current user");
        verifyNoInteractions(client);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "select * from goals where user_id = :currentUserId",
            "SELECT * FROM goals g\nWHERE g.id = :id\n  AND g.user_id=:currentUserId",
            "select * from topics t left join user_topic_progress p on p.topic_id = t.id and p.user_id = :currentUserId",
            "update goals set title = :title where id = :id and user_id = :currentUserId",
            "delete from goals where id = :id and user_id = :currentUserId",
            "insert into goals (user_id, title) values (:currentUserId, :title) returning id",
            "insert into notes (user_id, goal_id) select g.user_id, g.id from goals g where g.user_id = :currentUserId"
    })
    void scopedSqlIsAccepted(String sql) {
        assertThatCode(() -> UserScopedJdbc.requireScope(sql)).doesNotThrowAnyException();
    }

    @Test
    void theCurrentUserCannotBeReplaced() {
        JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
        when(client.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);

        assertThatThrownBy(() -> jdbc.sql("select * from goals where user_id = :currentUserId")
                .param("currentUserId", UUID.randomUUID())).isInstanceOf(IllegalArgumentException.class);
    }
}
