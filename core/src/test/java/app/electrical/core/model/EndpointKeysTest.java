package app.electrical.core.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EndpointKeysTest {

    @Test
    void endpointsBuildTheirNodeKeysThroughTheSharedBuilders() {
        assertThat(new Endpoint.PoleTerminal("e", 2, PoleSide.INPUT).nodeKey())
                .isEqualTo(Endpoint.poleKey("e", 2, PoleSide.INPUT)).isEqualTo("p:e:2:input");
        assertThat(new Endpoint.PoleTerminal("e", 1, PoleSide.COIL).nodeKey()).isEqualTo("p:e:1:coil");
        assertThat(new Endpoint.BlockTerminal("b", 3, ContactSide.LEFT).nodeKey())
                .isEqualTo(Endpoint.blockKey("b", 3)).isEqualTo("t:b:3");
        assertThat(new Endpoint.CableWireRef("w").nodeKey()).isEqualTo(Endpoint.cableWireKey("w")).isEqualTo("w:w");
        assertThat(new Endpoint.BusbarFeed("s", 1).nodeKey()).isEqualTo(Endpoint.feedKey("s", 1)).isEqualTo("b:s:1");
    }

    @Test
    void contactSideIsNotPartOfTheBlockKey() {
        assertThat(new Endpoint.BlockTerminal("b", 0, ContactSide.LEFT).nodeKey())
                .isEqualTo(new Endpoint.BlockTerminal("b", 0, ContactSide.RIGHT).nodeKey());
    }
}
