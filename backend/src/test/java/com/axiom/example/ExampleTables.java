package com.axiom.example;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Stands in for the Flyway migration that a real module would have. */
@Component
@Profile("example")
class ExampleTables implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    ExampleTables(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.execute("""
                create table if not exists example_books (
                    id      uuid primary key default gen_random_uuid(),
                    user_id uuid not null references users (id) on delete cascade,
                    title   text not null,
                    unique (user_id, id)
                );
                create table if not exists example_pages (
                    id      uuid primary key default gen_random_uuid(),
                    user_id uuid not null,
                    book_id uuid not null,
                    text    text not null,
                    -- Composite: a page cannot point to another user's book.
                    foreign key (user_id, book_id) references example_books (user_id, id) on delete cascade
                );""");
    }
}
