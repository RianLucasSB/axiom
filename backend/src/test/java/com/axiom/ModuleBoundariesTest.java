package com.axiom;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import java.util.List;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** ADR-0001: domain modules must not depend directly on each other. */
class ModuleBoundariesTest {

    static final List<String> MODULES = List.of("identity", "goals", "curriculum", "execution", "knowledge",
            "assessment");

    static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.axiom");

    static List<String> modules() {
        return MODULES;
    }

    @ParameterizedTest
    @MethodSource("modules")
    void moduleDoesNotDependOnOtherModules(String module) {
        String[] others = MODULES.stream()
                .filter(other -> !other.equals(module))
                .map(other -> "com.axiom." + other + "..")
                .toArray(String[]::new);

        noClasses().that().resideInAPackage("com.axiom." + module + "..")
                .should().dependOnClassesThat().resideInAnyPackage(others)
                .allowEmptyShould(true)
                .check(CLASSES);
    }
}
