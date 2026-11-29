package app.electrical.core.validation;

import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.model.InputCable;
import app.electrical.core.model.PanelContent;
import app.electrical.core.model.Rail;
import app.electrical.core.support.Panels;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Boundary values (0, 1, max, max + 1, negative, int extremes) of every scaled-integer field. */
class ScaledFieldBoundariesTest {

    /** A scaled field: how to put a stored value into a panel, where it is reported and its limits. */
    record Field(String name, IntFunction<PanelContent> with, String path, int max, double maxDecimal,
                 boolean zeroAllowed, String code) {
        @Override
        public String toString() {
            return name;
        }

        Violation violation() {
            return new Violation(path, code, Map.of("min", 0.0, "max", maxDecimal));
        }
    }

    private static PanelContent cable(int voltage, int frequency, int crossSection) {
        return Panels.withCables(Panels.base(), List.of(new InputCable(Panels.id(900), "", voltage, frequency,
                crossSection, Panels.inputCable(900, 1).wires())), List.of());
    }

    static Stream<Field> fields() {
        return Stream.of(
                new Field("voltage (tenths)", v -> cable(v, 5000, 400), "content.inputCables[0].voltage",
                        999_999, 99999.9, false, "value.out_of_range_above_min"),
                new Field("frequency (hundredths)", f -> cable(2300, f, 400), "content.inputCables[0].frequency",
                        99_999, 999.99, true, "value.out_of_range"),
                new Field("cross-section (hundredths)", c -> cable(2300, 5000, c),
                        "content.inputCables[0].crossSection", 99_999, 999.99, false,
                        "value.out_of_range_above_min"),
                new Field("rail spacing (tenths)", s -> Panels.withRails(Panels.base(),
                        new Rail(Panels.id(5001), s, List.of(), List.of(), List.of())), "content.rails[0].spacingMm",
                        999_999, 99999.9, true, "value.out_of_range"));
    }

    private static Stream<Arguments> fieldsAndValues(boolean valid) {
        return fields().flatMap(f -> {
            Stream<Integer> values = valid
                    ? Stream.of(1, f.max() - 1, f.max())
                    : Stream.of(f.max() + 1, f.max() + 2, 10 * f.max(), -1, Integer.MIN_VALUE, Integer.MAX_VALUE);
            return values.map(v -> Arguments.of(Named.of(f.name(), f), v));
        });
    }

    static Stream<Arguments> acceptedValues() {
        return fieldsAndValues(true);
    }

    static Stream<Arguments> rejectedValues() {
        return fieldsAndValues(false);
    }

    @ParameterizedTest(name = "{0} = {1}")
    @MethodSource("acceptedValues")
    void aValueWithinTheRangeIsAccepted(Field field, int value) {
        assertThat(PanelValidator.validateContent(field.with().apply(value))).isEmpty();
    }

    @ParameterizedTest(name = "{0} = {1}")
    @MethodSource("rejectedValues")
    void aValueOutsideTheRangeIsReportedWithTheDecimalLimit(Field field, int value) {
        assertThat(PanelValidator.validateContent(field.with().apply(value))).containsExactly(field.violation());
    }

    @ParameterizedTest
    @MethodSource("fields")
    void zeroFollowsTheFieldRule(Field field) {
        List<Violation> violations = PanelValidator.validateContent(field.with().apply(0));

        if (field.zeroAllowed()) {
            assertThat(violations).isEmpty();
        } else {
            assertThat(violations).containsExactly(field.violation());
        }
    }
}
