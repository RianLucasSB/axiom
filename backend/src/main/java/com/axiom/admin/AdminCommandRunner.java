package com.axiom.admin;

import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Runs the one {@link AdminCommand} named by {@code --axiom.command}. Without that option, it does not exist. */
@Component
@ConditionalOnProperty("axiom.command")
class AdminCommandRunner implements ApplicationRunner {

    private final List<AdminCommand> commands;

    AdminCommandRunner(List<AdminCommand> commands) {
        this.commands = commands;
    }

    @Override
    public void run(ApplicationArguments args) {
        String name = AdminCommand.required(args, "axiom.command");
        commands.stream()
                .filter(command -> command.names().contains(name))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown command: " + name))
                .run(name, args);
    }
}
