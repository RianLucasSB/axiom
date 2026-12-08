package com.axiom;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Context test: boots the full Spring application context and fails if it cannot start. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AxiomApplicationTests {

    @Test
    void contextLoads() {
    }
}
