package com.axiom.example;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.test.context.ActiveProfiles;

import com.axiom.TestcontainersConfiguration;
import com.axiom.identity.ApiClient;
import com.axiom.identity.TestUsers;

/** Model isolation test: two users, real login, HTTP and Postgres. Copy it for each new module with user data. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("example")
class UserIsolationIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    @Autowired
    ExampleRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    ApiClient ana;
    ApiClient bia;
    String biasBook;
    String biasPage;

    @BeforeEach
    void setUp() throws Exception {
        ana = TestUsers.signIn(context, port);
        bia = TestUsers.signIn(context, port);
        biasBook = createdId(bia.post("/api/example/books", "{\"title\":\"Da Bia\"}"));
        biasPage = createdId(bia.post("/api/example/books/" + biasBook + "/pages", "{\"text\":\"Segredo\"}"));
    }

    @Test
    void ownerReadsAndChangesTheirOwnData() throws Exception {
        assertThat(bia.put("/api/example/books/" + biasBook, "{\"title\":\"Novo\"}").statusCode()).isEqualTo(204);
        assertThat(bia.get("/api/example/books").body()).contains("Novo");
        assertThat(bia.put("/api/example/pages/" + biasPage, "{\"text\":\"Outro\"}").statusCode()).isEqualTo(204);
        assertThat(bia.get("/api/example/pages/" + biasPage).body()).contains("Outro");
        assertThat(bia.delete("/api/example/books/" + biasBook).statusCode()).isEqualTo(204);
        assertThat(bia.get("/api/example/books/" + biasBook).statusCode()).isEqualTo(404);
    }

    @Test
    void anotherUserCannotRead() throws Exception {
        assertThat(ana.get("/api/example/books").body()).isEqualTo("[]");
        assertNotFound(ana.get("/api/example/books/" + biasBook));
        assertNotFound(ana.get("/api/example/pages/" + biasPage));
    }

    @Test
    void anotherUserCannotChange() throws Exception {
        assertNotFound(ana.put("/api/example/books/" + biasBook, "{\"title\":\"Invadido\"}"));
        assertNotFound(ana.delete("/api/example/books/" + biasBook));
        assertNotFound(ana.post("/api/example/books/" + biasBook + "/pages", "{\"text\":\"Invadido\"}"));
        assertNotFound(ana.put("/api/example/pages/" + biasPage, "{\"text\":\"Invadido\"}"));

        assertThat(jdbc.queryForObject("select title from example_books where id = ?::uuid", String.class, biasBook))
                .isEqualTo("Da Bia");
        assertThat(jdbc.queryForList("select text from example_pages where book_id = ?::uuid", String.class, biasBook))
                .containsExactly("Segredo");
    }

    @Test
    void anotherUsersRowLooksLikeAMissingOne() throws Exception {
        assertThat(ana.get("/api/example/books/" + biasBook).body())
                .isEqualTo(ana.get("/api/example/books/" + UUID.randomUUID()).body());
    }

    @Test
    void databaseRefusesAReferenceToAnotherUsersRow() {
        assertThatThrownBy(() -> jdbc.update("""
                insert into example_pages (user_id, book_id, text)
                select id, ?::uuid, 'x' from users
                where id <> (select user_id from example_books where id = ?::uuid) limit 1""", biasBook, biasBook))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void withoutAUserNothingIsRead() throws Exception {
        assertThat(new ApiClient(port).get("/api/example/books").statusCode()).isEqualTo(401);
        assertThatThrownBy(repository::findBooks).isInstanceOf(AuthenticationCredentialsNotFoundException.class);
    }

    private static String createdId(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(201);
        return JsonPath.read(response.body(), "$.id");
    }

    private static void assertNotFound(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).isEqualTo("{\"error\":\"not_found\"}");
    }
}
