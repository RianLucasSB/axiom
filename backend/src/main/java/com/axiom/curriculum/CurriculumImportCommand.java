package com.axiom.curriculum;

import java.nio.file.Path;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.stereotype.Component;

import com.axiom.admin.AdminCommand;

/**
 * Administrative command {@code import-curriculum}: imports the YAMLs of {@code --curriculum-dir} (default
 * {@code ../curriculum}, which fits running from {@code backend/}) and logs the report.
 */
@Component
class CurriculumImportCommand implements AdminCommand {

    private static final String DIRECTORY_OPTION = "curriculum-dir";
    private static final String DEFAULT_DIRECTORY = "../curriculum";

    private static final Logger log = LoggerFactory.getLogger(CurriculumImportCommand.class);

    private final CurriculumImporter importer;

    CurriculumImportCommand(CurriculumImporter importer) {
        this.importer = importer;
    }

    @Override
    public Set<String> names() {
        return Set.of("import-curriculum");
    }

    @Override
    public void run(String name, ApplicationArguments args) {
        Path directory = Path.of(args.containsOption(DIRECTORY_OPTION)
                ? AdminCommand.required(args, DIRECTORY_OPTION) : DEFAULT_DIRECTORY);
        ImportReport report = importer.importAll(CurriculumFiles.read(directory));
        log.info("Curriculum imported from {}\n{}", directory.toAbsolutePath().normalize(), report.format());
    }
}
