package com.axiom.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.DefaultApplicationArguments;

class AdminCommandRunnerTest {

    final List<String> executed = new ArrayList<>();
    final AdminCommandRunner runner = new AdminCommandRunner(List.of(command("one", "two"), command("three")));

    @Test
    void runsOnlyTheNamedCommand() {
        runner.run(new DefaultApplicationArguments("--axiom.command=two"));

        assertThat(executed).containsExactly("two");
    }

    @Test
    void unknownCommandFails() {
        assertThatThrownBy(() -> runner.run(new DefaultApplicationArguments("--axiom.command=four")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown command: four");
        assertThat(executed).isEmpty();
    }

    private AdminCommand command(String... names) {
        return new AdminCommand() {
            @Override
            public Set<String> names() {
                return Set.of(names);
            }

            @Override
            public void run(String name, ApplicationArguments args) {
                executed.add(name);
            }
        };
    }
}
