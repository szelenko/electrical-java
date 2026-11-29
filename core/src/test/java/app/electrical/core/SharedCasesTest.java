package app.electrical.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.abort;

import app.electrical.core.model.PanelContent;
import app.electrical.core.shortcircuit.ShortCircuit;
import app.electrical.core.shortcircuit.ShortCircuitChecker;
import app.electrical.core.support.Fixtures;
import app.electrical.core.support.OnlineContentAdapter;
import app.electrical.core.support.Panels;
import app.electrical.core.support.UnrepresentableException;
import app.electrical.core.validation.PanelValidator;
import app.electrical.core.validation.Violation;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Runs every case of {@code shared/fixtures/short-circuit-cases.json} through the online-content adapter, the
 * validator and the short-circuit check. A case the Java model cannot represent is skipped with the adapter's
 * reason (an aborted test, visible in the report), never dropped silently.
 */
class SharedCasesTest {

    record Case(String name, JsonNode panel, JsonNode expected) {
        @Override
        public String toString() {
            return name;
        }
    }

    static List<Case> all() {
        List<Case> cases = new ArrayList<>();
        Fixtures.json("short-circuit-cases.json").get("cases")
                .forEach(c -> cases.add(new Case(c.get("name").asText(), c.get("panel"), c.get("expected"))));
        return cases;
    }

    static Stream<Case> validCases() {
        return all().stream().filter(c -> c.expected().get("valid").asBoolean());
    }

    static Stream<Case> invalidCases() {
        return all().stream().filter(c -> !c.expected().get("valid").asBoolean());
    }

    private static PanelContent adapt(Case c) {
        try {
            return OnlineContentAdapter.toContent(c.panel());
        } catch (UnrepresentableException e) {
            abort("Unrepresentable in the Java model: " + e.getMessage());
            throw new IllegalStateException(e);
        }
    }

    private static Set<String> strings(JsonNode array) {
        Set<String> set = new HashSet<>();
        array.forEach(n -> set.add(n.asText()));
        return set;
    }

    @Test
    void theFixtureFileHasValidAndInvalidCases() {
        assertThat(all()).hasSizeGreaterThan(100);
        assertThat(validCases().count()).isPositive();
        assertThat(invalidCases().count()).isPositive();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("validCases")
    void validCaseHasTheExpectedShortCircuitGroups(Case c) {
        PanelContent content = adapt(c);

        List<ShortCircuit> actual = ShortCircuitChecker.check(content);

        // sources and wireIds are compared as sets per group, the groups as a set
        assertThat(groupsOf(actual)).isEqualTo(groupsOfExpected(c.expected().get("groups")));
        assertThat(actual).hasSize(c.expected().get("groups").size());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("validCases")
    void validCaseIsAcceptedByTheValidator(Case c) {
        PanelContent content = adapt(c);

        assertThat(PanelValidator.validateContent(content)).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCases")
    void invalidCaseReportsTheExpectedViolationPaths(Case c) {
        PanelContent content = adapt(c);

        List<Violation> violations = PanelValidator.validate(Panels.panel("Panel", content));

        assertThat(violations).extracting(Violation::path).containsExactlyInAnyOrderElementsOf(
                strings(c.expected().get("violations")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCases")
    void shortCircuitCheckToleratesInvalidCase(Case c) {
        PanelContent content = adapt(c);

        assertThat(ShortCircuitChecker.check(content)).isNotNull();
    }

    private static Set<List<Set<String>>> groupsOf(List<ShortCircuit> groups) {
        Set<List<Set<String>>> result = new HashSet<>();
        groups.forEach(g -> result.add(List.of(Set.copyOf(g.sources()), Set.copyOf(g.wireIds()))));
        return result;
    }

    private static Set<List<Set<String>>> groupsOfExpected(JsonNode groups) {
        Set<List<Set<String>>> result = new HashSet<>();
        groups.forEach(g -> result.add(List.of(strings(g.get("sources")), strings(g.get("wireIds")))));
        return result;
    }
}
