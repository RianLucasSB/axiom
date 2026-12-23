package com.axiom;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.axiom.userdata.SharedData;
import com.axiom.userdata.UserScopedJdbc;

/** Domain modules reach the database only through {@link UserScopedJdbc}, so the user scope cannot be bypassed. */
class UserScopeArchitectureTest {

    /** Everything that can run SQL. Fails closed: only entity mapping and what reads results are let through. */
    static final DescribedPredicate<JavaClass> DIRECT_DATABASE_ACCESS =
            resideInAnyPackage("org.springframework.jdbc..", "org.springframework.data..", "org.springframework.orm..",
                    "jakarta.persistence..", "javax.sql..")
                    .and(not(belongToAnyOf(RowMapper.class, JdbcClient.MappedQuerySpec.class)))
                    .and(not(resideInAnyPackage("org.springframework.data.annotation..",
                            "org.springframework.data.relational.core.mapping..")))
                    .or(assignableTo(java.sql.Connection.class))
                    .or(assignableTo(java.sql.Statement.class))
                    .or(assignableTo(java.sql.DriverManager.class))
                    .as("give direct access to the database");

    /** {@code identity} is exempt because it runs before there is a current user (login). */
    static final ArchRule ONLY_SCOPED_ACCESS = noClasses()
            .that().resideInAPackage("com.axiom..")
            .and().resideOutsideOfPackages("com.axiom.identity..", "com.axiom.userdata..")
            .and().areNotAnnotatedWith(SharedData.class)
            .should().dependOnClassesThat(DIRECT_DATABASE_ACCESS)
            .because("user data must go through UserScopedJdbc; data that belongs to no user needs @SharedData "
                    + "(see backend/README.md)");

    @Test
    void domainModulesOnlyUseScopedAccess() {
        ONLY_SCOPED_ACCESS.check(ModuleBoundariesTest.CLASSES);
    }

    @Test
    void userDataDoesNotDependOnDomainModules() {
        noClasses().that().resideInAPackage("com.axiom.userdata..")
                .should().dependOnClassesThat().resideInAnyPackage(ModuleBoundariesTest.MODULES.stream()
                        .map(module -> "com.axiom." + module + "..").toArray(String[]::new))
                .check(ModuleBoundariesTest.CLASSES);
    }

    @Test
    void ruleCatchesARepositoryThatSkipsTheScope() {
        assertViolation(WithJdbcClient.class);
        assertViolation(WithJdbcTemplate.class);
        assertViolation(WithSpringData.class);
    }

    @Test
    void ruleAcceptsScopedAndSharedRepositories() {
        // Together, because the rule fails when every class given to it is exempt.
        assertThatCode(() -> ONLY_SCOPED_ACCESS.check(new ClassFileImporter().importClasses(
                Class.forName("com.axiom.example.ExampleRepository"), Shared.class)))
                .doesNotThrowAnyException();
    }

    private static void assertViolation(Class<?> type) {
        assertThatThrownBy(() -> ONLY_SCOPED_ACCESS.check(new ClassFileImporter().importClasses(type)))
                .isInstanceOf(AssertionError.class).hasMessageContaining(type.getSimpleName());
    }

    record WithJdbcClient(JdbcClient jdbc) {

        int deleteAll() {
            return jdbc.sql("delete from goals").update();
        }
    }

    record WithJdbcTemplate(JdbcTemplate jdbc) {
    }

    interface WithSpringData extends ListCrudRepository<String, Long> {
    }

    @SharedData("test")
    record Shared(JdbcClient jdbc) {
    }
}
