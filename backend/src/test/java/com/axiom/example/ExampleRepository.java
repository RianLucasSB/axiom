package com.axiom.example;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import com.axiom.userdata.UserScopedJdbc;

@Repository
@Profile("example")
class ExampleRepository {

    private final UserScopedJdbc jdbc;

    ExampleRepository(UserScopedJdbc jdbc) {
        this.jdbc = jdbc;
    }

    Book createBook(String title) {
        return jdbc.sql("""
                        insert into example_books (user_id, title) values (:currentUserId, :title)
                        returning id, title""")
                .param("title", title).query(ExampleRepository::mapBook).single();
    }

    List<Book> findBooks() {
        return jdbc.sql("select id, title from example_books where user_id = :currentUserId order by title")
                .query(ExampleRepository::mapBook).list();
    }

    Optional<Book> findBook(UUID id) {
        return jdbc.sql("select id, title from example_books where id = :id and user_id = :currentUserId")
                .param("id", id).query(ExampleRepository::mapBook).optional();
    }

    boolean renameBook(UUID id, String title) {
        return jdbc.sql("update example_books set title = :title where id = :id and user_id = :currentUserId")
                .param("id", id).param("title", title).update() == 1;
    }

    boolean deleteBook(UUID id) {
        return jdbc.sql("delete from example_books where id = :id and user_id = :currentUserId")
                .param("id", id).update() == 1;
    }

    /** Empty when the book does not exist or belongs to someone else. */
    Optional<Page> createPage(UUID bookId, String text) {
        return jdbc.sql("""
                        insert into example_pages (user_id, book_id, text)
                        select b.user_id, b.id, :text from example_books b
                        where b.id = :bookId and b.user_id = :currentUserId
                        returning id, text""")
                .param("bookId", bookId).param("text", text).query(ExampleRepository::mapPage).optional();
    }

    Optional<Page> findPage(UUID id) {
        return jdbc.sql("select id, text from example_pages where id = :id and user_id = :currentUserId")
                .param("id", id).query(ExampleRepository::mapPage).optional();
    }

    boolean rewritePage(UUID id, String text) {
        return jdbc.sql("update example_pages set text = :text where id = :id and user_id = :currentUserId")
                .param("id", id).param("text", text).update() == 1;
    }

    private static Book mapBook(ResultSet rs, int row) throws SQLException {
        return new Book(rs.getObject("id", UUID.class), rs.getString("title"));
    }

    private static Page mapPage(ResultSet rs, int row) throws SQLException {
        return new Page(rs.getObject("id", UUID.class), rs.getString("text"));
    }

    record Book(UUID id, String title) {
    }

    record Page(UUID id, String text) {
    }
}
