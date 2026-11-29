package app.electrical.core.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PhasesTest {

    @Test
    void mapsOneAndThree() {
        assertThat(Phases.of(1)).contains(Phases.ONE);
        assertThat(Phases.of(3)).contains(Phases.THREE);
        assertThat(Phases.ONE.count()).isEqualTo(1);
        assertThat(Phases.THREE.count()).isEqualTo(3);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2, 4, -1, Integer.MAX_VALUE})
    void anythingElseIsEmpty(int count) {
        assertThat(Phases.of(count)).isEqualTo(Optional.empty());
    }

    @Test
    void atsTerminalCountsFollowThePhases() {
        assertThat(Ats.inputCount(Phases.ONE)).isEqualTo(4);
        assertThat(Ats.outputCount(Phases.ONE)).isEqualTo(2);
        assertThat(Ats.inputCount(Phases.THREE)).isEqualTo(8);
        assertThat(Ats.outputCount(Phases.THREE)).isEqualTo(4);
    }

    @Test
    void accessoryTerminalsFollowThePhases() {
        assertThat(AccessoryType.LAMP.terminals(AccessoryPhases.THREE).input()).containsExactly(0, 1, 2, 3);
        assertThat(AccessoryType.LAMP.terminals(AccessoryPhases.ONE).input()).containsExactly(0, 3);
        assertThat(AccessoryType.SOCKET.terminals(AccessoryPhases.NONE).input()).containsExactly(0, 3, 4);
        assertThat(AccessoryType.SPD.terminals(AccessoryPhases.ONE).output()).containsExactly(4);
    }
}
