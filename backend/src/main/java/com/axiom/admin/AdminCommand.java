package com.axiom.admin;

import java.util.List;
import java.util.Set;

import org.springframework.boot.ApplicationArguments;

/** Commands that a domain module offers to the administrator, run by {@link AdminCommandRunner}. */
public interface AdminCommand {

    /** Values of {@code --axiom.command} handled by this bean. */
    Set<String> names();

    /** Throws to fail the process with a non-zero exit code. */
    void run(String name, ApplicationArguments args);

    static String required(ApplicationArguments args, String option) {
        List<String> values = args.getOptionValues(option);
        if (values == null || values.size() != 1 || values.getFirst().isBlank()) {
            throw new IllegalArgumentException("Missing option --" + option);
        }
        return values.getFirst().strip();
    }
}
