package app.electrical.core.validation;

import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.support.Fixtures;
import app.electrical.core.support.RuleCases;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * Every code of {@code shared/fixtures/violation-codes.json} is produced by at least one Error case of the rule
 * catalogue, except the codes that cannot occur in the Java edition (online-only, or made unrepresentable by the
 * immutable model and the strict file reader). The exception list is explicit, so a new code in the fixture fails
 * here until it is covered or consciously listed.
 */
class ViolationCoverageTest {

    /** Online-only (account, PDF, request-shape) codes and rules the Java model cannot violate. */
    private static final Set<String> NOT_APPLICABLE = Set.of(
            // account / online only
            "email.invalid", "email.already_registered", "password.too_weak",
            // PDF export / layout migration: the desktop format has no layoutVersion, the PDF is built locally
            "layout_version.downgrade", "pdf.layout_outdated", "pdf.svg_invalid", "pdf.svg_too_large",
            // web file exchange (import/export endpoints): the desktop reader reports its own format errors (PanelFormatException)
            "export.layout_outdated", "export.unrepresentable", "import.invalid_json", "import.invalid_number",
            "import.invalid_type", "import.invalid_value", "import.missing_property", "import.newer_version",
            "import.unknown_property", "import.unsupported_version",
            // web bundle (zip) exchange: the desktop reports its own BundleException reasons
            "export.nothing_to_export", "import.archive_too_large", "import.empty_archive",
            "import.invalid_archive", "import.too_many_files", "import.name_conflict", "import.not_processed",
            // request-level type/shape errors: the file reader rejects them (format errors, not violations)
            "value.not_a_list", "value.blank", "value.required", "value.invalid_type", "value.invalid",
            "value.too_many_decimals", "value.too_short", "endpoint.shape",
            // fields of another element kind and null/unknown enum values cannot be represented by the sealed model
            "device.state_forbidden", "device.on_required", "device.style_required", "device.poles_required",
            "device.accessory_type_forbidden", "device.phases_forbidden",
            "ats.state_required", "ats.on_forbidden", "ats.poles_forbidden", "ats.style_forbidden",
            "ats.accessory_type_forbidden", "ats.phases_forbidden", "ats.phases_invalid",
            "accessory.type_required", "accessory.phases_invalid", "accessory.on_forbidden",
            "accessory.state_forbidden", "accessory.style_forbidden", "accessory.poles_forbidden");

    private static Set<String> contractCodes() {
        Set<String> codes = new TreeSet<>();
        Fixtures.json("violation-codes.json").fieldNames().forEachRemaining(codes::add);
        return codes;
    }

    private static Set<String> producedCodes() {
        Set<String> codes = new TreeSet<>();
        RuleCases.errors().forEach(rule -> PanelValidator.validate(rule.panel())
                .forEach(v -> codes.add(v.code())));
        return codes;
    }

    @Test
    void everyApplicableCodeOfTheContractHasAnErrorCaseThatProducesIt() {
        List<String> uncovered = new ArrayList<>(contractCodes());
        uncovered.removeAll(producedCodes());
        uncovered.removeAll(NOT_APPLICABLE);

        assertThat(uncovered).as("codes in violation-codes.json without an Error case").isEmpty();
    }

    @Test
    void theNotApplicableListHoldsOnlyContractCodesThatNoCaseProduces() {
        assertThat(contractCodes()).containsAll(NOT_APPLICABLE);
        assertThat(producedCodes()).doesNotContainAnyElementsOf(NOT_APPLICABLE);
    }

    @Test
    void everyErrorCaseNamesTheExactPathCodeAndParametersTheValidatorEmits() {
        for (RuleCases.Error rule : RuleCases.errors()) {
            assertThat(PanelValidator.validate(rule.panel()))
                    .as(rule.name())
                    .contains(new Violation(rule.path(), rule.code(), rule.params()));
        }
    }

    @Test
    void everyErrorCaseNamesItsPath() {
        // the parameter names of each code are compared for equality with the contract in ViolationContractTest
        for (RuleCases.Error rule : RuleCases.errors()) {
            assertThat(rule.path()).as(rule.name()).isNotNull();
        }
    }
}
