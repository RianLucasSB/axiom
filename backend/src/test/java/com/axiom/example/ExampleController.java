package com.axiom.example;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Someone else's row gets the same 404 as one that does not exist, so ids reveal nothing. */
@RestController
@RequestMapping("/api/example")
@Profile("example")
class ExampleController {

    private final ExampleRepository repository;

    ExampleController(ExampleRepository repository) {
        this.repository = repository;
    }

    @PostMapping("/books")
    ResponseEntity<Object> createBook(@RequestBody BookRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(repository.createBook(body.title()));
    }

    @GetMapping("/books")
    List<ExampleRepository.Book> books() {
        return repository.findBooks();
    }

    @GetMapping("/books/{id}")
    ResponseEntity<Object> book(@PathVariable UUID id) {
        return okOrNotFound(repository.findBook(id));
    }

    @PutMapping("/books/{id}")
    ResponseEntity<Object> renameBook(@PathVariable UUID id, @RequestBody BookRequest body) {
        return noContentOrNotFound(repository.renameBook(id, body.title()));
    }

    @DeleteMapping("/books/{id}")
    ResponseEntity<Object> deleteBook(@PathVariable UUID id) {
        return noContentOrNotFound(repository.deleteBook(id));
    }

    @PostMapping("/books/{id}/pages")
    ResponseEntity<Object> createPage(@PathVariable UUID id, @RequestBody PageRequest body) {
        return repository.createPage(id, body.text())
                .map(page -> ResponseEntity.status(HttpStatus.CREATED).body((Object) page))
                .orElseGet(ExampleController::notFound);
    }

    @GetMapping("/pages/{id}")
    ResponseEntity<Object> page(@PathVariable UUID id) {
        return okOrNotFound(repository.findPage(id));
    }

    @PutMapping("/pages/{id}")
    ResponseEntity<Object> rewritePage(@PathVariable UUID id, @RequestBody PageRequest body) {
        return noContentOrNotFound(repository.rewritePage(id, body.text()));
    }

    private static ResponseEntity<Object> okOrNotFound(Optional<?> found) {
        return found.map(value -> ResponseEntity.ok((Object) value)).orElseGet(ExampleController::notFound);
    }

    private static ResponseEntity<Object> noContentOrNotFound(boolean changed) {
        return changed ? ResponseEntity.noContent().build() : notFound();
    }

    private static ResponseEntity<Object> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "not_found"));
    }

    record BookRequest(String title) {
    }

    record PageRequest(String text) {
    }
}
