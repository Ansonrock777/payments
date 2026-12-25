package io.github.ansonrock777.payments.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import io.github.ansonrock777.payments.architecture.fixture.algorithm.ImpureAlgorithm;
import org.junit.jupiter.api.Test;

/**
 * The hand-written algorithms (state table, limiters, heap, topological sort, cache, backoff) live in
 * packages named "algorithm" and are plain Java. That keeps them fast to test and easy to explain.
 */
class AlgorithmPurityTest {

    static final ArchRule ALGORITHMS_ARE_PLAIN_JAVA = noClasses()
            .that()
            .resideInAPackage("..algorithm..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("org.springframework..", "java.sql..", "javax.sql..", "tools.jackson..")
            .because("the hand-written algorithms must stay plain Java")
            // The first algorithm arrives in M1.2; remove this line then.
            .allowEmptyShould(true);

    @Test
    void algorithmsHaveNoFrameworkDependencies() {
        ALGORITHMS_ARE_PLAIN_JAVA.check(new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("io.github.ansonrock777.payments"));
    }

    @Test
    void theRuleCatchesAnAlgorithmThatUsesSpring() {
        var impure = new ClassFileImporter().importClasses(ImpureAlgorithm.class);
        assertThatThrownBy(() -> ALGORITHMS_ARE_PLAIN_JAVA.check(impure))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("ImpureAlgorithm");
    }
}
