package com.axiom.curriculum;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Two small tracks on disk; {@code second-topic} depends on {@code first-topic}, of the other track. */
class CurriculumFixture {

    final Path root;

    CurriculumFixture(Path root) throws IOException {
        this.root = root;
        write("01-first/track.yaml", """
                slug: first-track
                title: First
                kind: technical
                skills:
                  - slug: first-skill
                    title: First skill
                    modules:
                      - slug: first-module
                        title: First module
                        topics: [first-topic]
                """);
        write("01-first/topics.yaml", """
                - id: first-topic
                  title: First topic
                  prerequisites: []
                  difficulty: foundational
                  estimated_hours: 4
                  learning_objectives:
                    - Explain it
                    - Apply it
                  resources:
                    - type: course
                      title: "Course"
                      url: "https://example.com/course"
                      priority: primary
                      status: done
                      notes: "Notes"
                    - type: practice
                      title: "Exercise"
                      url: ""
                      priority: practice
                      status: not_started
                """);
        write("02-second/track.yaml", """
                slug: second-track
                title: Second
                kind: english
                skills:
                  - slug: second-skill
                    title: Second skill
                    description: What it is
                    modules:
                      - slug: second-module
                        title: Second module
                        topics: [second-topic]
                """);
        write("02-second/topics.yaml", """
                - id: second-topic
                  title: Second topic
                  prerequisites: [first-topic]
                  difficulty: advanced
                  estimated_hours: 8
                """);
    }

    void write(String file, String content) throws IOException {
        Path path = root.resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    void replace(String file, String text, String replacement) throws IOException {
        String content = Files.readString(root.resolve(file));
        if (!content.contains(text)) {
            throw new IllegalArgumentException(file + " does not contain: " + text);
        }
        write(file, content.replace(text, replacement));
    }
}
