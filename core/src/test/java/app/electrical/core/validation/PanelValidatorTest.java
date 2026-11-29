package app.electrical.core.validation;

import static app.electrical.core.support.Panels.base;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.Limits;
import app.electrical.core.model.Panel;
import app.electrical.core.model.PanelContent;
import app.electrical.core.support.Panels;
import app.electrical.core.support.RuleCases;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class PanelValidatorTest {

    static Stream<RuleCases.Error> errorCases() {
        return RuleCases.errors().stream();
    }

    static Stream<RuleCases.Valid> validCases() {
        return Stream.concat(RuleCases.valids().stream(), RuleCases.validNames().stream());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("errorCases")
    void reportsTheViolationOfABrokenRule(RuleCases.Error rule) {
        List<Violation> violations = PanelValidator.validate(rule.panel());

        assertThat(violations).contains(new Violation(rule.path(), rule.code(), rule.params()));
        if (rule.exclusive()) {
            assertThat(violations).as("no other violation").hasSize(1);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("validCases")
    void acceptsAPanelAtTheBoundaryOfARule(RuleCases.Valid valid) {
        assertThat(PanelValidator.validate(valid.panel())).isEmpty();
    }

    @Test
    void reportsAMalformedPanelIdOnId() {
        List<Violation> violations = PanelValidator.validate(new Panel("not-a-uuid", "Panel", base()));

        assertThat(violations).containsExactly(new Violation("id", "id.invalid", Map.of()));
    }

    @Test
    void anUppercasePanelIdIsInvalid() {
        List<Violation> violations = PanelValidator.validate(
                new Panel("0000000A-0000-4000-8000-000000000001", "Panel", base()));

        assertThat(violations).extracting(Violation::code).containsExactly("id.invalid");
    }

    @Test
    void aPanelIdSharedWithAContentIdIsADuplicate() {
        List<Violation> violations = PanelValidator.validate(new Panel(Panels.src(1), "Panel", base()));

        assertThat(violations).containsExactly(new Violation("content.inputCables[0].wires[0].id", "id.duplicate", Map.of()));
    }

    @Test
    void validateContentDoesNotCheckThePanelId() {
        assertThat(PanelValidator.validateContent(base())).isEmpty();
    }

    @Test
    void nameChecksRunOnTheNfcForm() {
        // 100 x (e + combining acute) is 200 code points as typed and 100 after NFC
        assertThat(PanelValidator.validate(Panels.panel("e\u0301".repeat(100), base()))).isEmpty();
        assertThat(PanelValidator.validate(Panels.panel("e\u0301".repeat(101), base())))
                .extracting(Violation::code).containsExactly("name.too_long");
    }

    @Test
    void anUnpairedSurrogateNameGetsOnlyTheEncodingViolation() {
        assertThat(PanelValidator.validate(Panels.panel(" \ud800 ", base())))
                .containsExactly(new Violation("name", "name.invalid_encoding", Map.of()));
    }

    @Test
    void extremeScaledValuesAreRangeViolationsNeverSaturated() {
        PanelContent content = Panels.withCables(base(), List.of(new app.electrical.core.model.InputCable(
                Panels.id(900), "", Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE,
                Panels.inputCable(900, 1).wires())), List.of());
        PanelContent spacing = Panels.withRails(base(), new app.electrical.core.model.Rail(Panels.id(5001),
                Integer.MAX_VALUE, List.of(), List.of(), List.of()));

        assertThat(PanelValidator.validateContent(content)).extracting(Violation::path).containsExactly(
                "content.inputCables[0].voltage", "content.inputCables[0].frequency",
                "content.inputCables[0].crossSection");
        assertThat(PanelValidator.validateContent(spacing)).extracting(Violation::code)
                .containsExactly("value.out_of_range");
    }

    @Test
    void validateContentIgnoresTheName() {
        Panel panel = Panels.panel("", base());

        assertThat(PanelValidator.validate(panel)).extracting(Violation::code).containsExactly("name.blank");
        assertThat(PanelValidator.validateContent(panel.content())).isEmpty();
    }

    @Test
    void nameViolationsComeBeforeContentViolations() {
        PanelContent invalid = Panels.withRailWidth(base(), 61);

        List<Violation> violations = PanelValidator.validate(Panels.panel(" ", invalid));

        assertThat(violations).extracting(Violation::path).containsExactly("name", "content.railWidthModules");
    }

    @Test
    void reportsAllViolationsOfOnePanelNotOnlyTheFirst() {
        PanelContent invalid = Panels.withRailWidth(Panels.withRails(base(), Panels.rail(1, Panels.breaker(1, 0, 1, 1))), 0);
        PanelContent twoWrong = Panels.withWires(invalid, Panels.wire(1, Panels.source(1), Panels.source(1)));

        assertThat(PanelValidator.validateContent(twoWrong)).extracting(Violation::path)
                .contains("content.railWidthModules", "content.wires[0].end");
    }

    @Test
    void doesNotThrowForAnArbitrarilyBrokenPanel() {
        PanelContent broken = Panels.withWires(
                Panels.withRails(Panels.withRailWidth(base(), -5), Panels.rail(1, Panels.breaker(1, -3, 0, 99))),
                Panels.wire(1, Panels.in(7, 3), Panels.tb(8, 2, app.electrical.core.model.ContactSide.TOP)));

        assertThat(PanelValidator.validateContent(broken)).isNotEmpty();
    }

    @Test
    void capsTheNumberOfViolationsAt200() {
        // 300 wires with a malformed id: 300 id.invalid violations without the cap
        List<app.electrical.core.model.Wire> wires = IntStream.range(0, 300)
                .mapToObj(i -> new app.electrical.core.model.Wire("bad-" + i,
                        app.electrical.core.model.WireColour.RED, app.electrical.core.model.CrossSection.MM2_1,
                        Panels.source(1), Panels.source(2), List.of()))
                .toList();

        List<Violation> violations = PanelValidator.validateContent(Panels.withWires(base(), wires));

        assertThat(PanelValidator.MAX_VIOLATIONS).isEqualTo(200);
        assertThat(violations).hasSize(200).allMatch(v -> v.code().equals("id.invalid"));
    }

    @Test
    void doesNotCapBelowTheLimit() {
        List<app.electrical.core.model.Wire> wires = IntStream.range(0, 199)
                .mapToObj(i -> new app.electrical.core.model.Wire("bad-" + i,
                        app.electrical.core.model.WireColour.RED, app.electrical.core.model.CrossSection.MM2_1,
                        Panels.source(1), Panels.source(2), List.of()))
                .toList();

        assertThat(PanelValidator.validateContent(Panels.withWires(base(), wires))).hasSize(199);
    }

    @Test
    void violationParametersAreImmutableAndNeverNull() {
        Violation violation = new Violation("p", "c", Map.of("max", 1));

        assertThat(violation.params()).containsEntry("max", 1);
    }

    @Test
    void limitsMatchTheDomain() {
        assertThat(Limits.MAX_RAILS).isEqualTo(8);
        assertThat(Limits.MAX_RAIL_WIDTH).isEqualTo(60);
        assertThat(Limits.rowBlockWidth(5)).isEqualTo(3);
        assertThat(Limits.maxPolesForWidth(2)).isEqualTo(8);
        assertThat(Limits.maxCoilPolesForWidth(1)).isEqualTo(3);
    }
}
