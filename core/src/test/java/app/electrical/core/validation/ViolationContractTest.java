package app.electrical.core.validation;

import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.support.Fixtures;
import app.electrical.core.support.RuleCases;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** The codes and parameter names the validator emits are the ones of {@code shared/fixtures/violation-codes.json}. */
class ViolationContractTest {

    private static Map<String, List<String>> contract() {
        JsonNode json = Fixtures.json("violation-codes.json");
        Map<String, List<String>> codes = new java.util.HashMap<>();
        json.properties().forEach(e -> {
            List<String> names = new ArrayList<>();
            e.getValue().forEach(n -> names.add(n.asText()));
            codes.put(e.getKey(), names);
        });
        return codes;
    }

    private static List<Violation> emitted() {
        List<Violation> all = new ArrayList<>();
        RuleCases.errors().forEach(rule -> all.addAll(PanelValidator.validate(rule.panel())));
        return all;
    }

    @Test
    void everyEmittedCodeIsListedInTheContract() {
        Map<String, List<String>> contract = contract();

        assertThat(emitted()).isNotEmpty().allSatisfy(v ->
                assertThat(contract).as("code %s at %s", v.code(), v.path()).containsKey(v.code()));
    }

    @Test
    void parameterNamesEqualTheContractNames() {
        Map<String, List<String>> contract = contract();

        assertThat(emitted()).allSatisfy(v -> assertThat(new TreeSet<>(v.params().keySet()))
                .as("parameters of %s at %s", v.code(), v.path())
                .containsExactlyElementsOf(new TreeSet<>(contract.get(v.code()))));
    }

    @Test
    void theRuleCatalogueCoversTheCodesTheValidatorCanEmit() {
        // codes that exist only online (auth, PDF) or that the immutable Java model makes unrepresentable
        // (fields of another element kind, null/unknown enum values, phases other than 1 or 3, decimals with too
        // many places) are not emitted by this validator
        List<String> expected = List.of(
                "id.invalid", "id.duplicate", "value.out_of_range", "value.out_of_range_above_min",
                "value.too_long", "value.too_small", "value.negative",
                "name.invalid_encoding", "name.blank", "name.surrounding_whitespace", "name.control_characters", "name.too_long",
                "input_cables.required", "input_cables.too_many", "output_cables.too_many", "cable.wire_count",
                "rails.too_many", "rail.does_not_fit", "rail.overlap", "rail_block.width", "row.too_many_blocks",
                "row.block_width_mismatch", "row.does_not_fit", "row.overlap", "device.pole_count",
                "device.pole_count_coil", "ats.too_narrow", "accessory.phases_required",
                "accessory.phases_forbidden", "busbars.too_many",
                "busbar.anchor_missing", "busbar.anchor_not_device", "busbar.anchor_has_coil",
                "busbar.coil_device", "busbar.too_few", "busbar.foreign_item", "busbar.gap", "busbar.mixed_sides",
                "busbar.already_covered", "wires.too_many", "wire.same_ends", "bends.too_many_per_wire",
                "bends.too_many_total", "endpoint.element_unknown", "endpoint.block_unknown",
                "endpoint.busbar_unknown", "endpoint.cable_wire_unknown", "endpoint.contact_side_row",
                "endpoint.contact_side_rail", "endpoint.terminal_unknown", "endpoint.feed_unknown");

        assertThat(emitted()).extracting(Violation::code).containsAll(expected);
        assertThat(contract().keySet()).containsAll(expected);
    }
}
