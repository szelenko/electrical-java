package app.electrical.core.editor;

import static app.electrical.core.editor.EditorFixtures.p;
import static org.assertj.core.api.Assertions.assertThat;

import app.electrical.core.geometry.Direction;
import app.electrical.core.geometry.Geometry;
import app.electrical.core.geometry.Pt;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** The automatic orthogonal route between two terminals and the route helpers (port of the web autoRoute spec). */
class AutoRouteTest {

    private static boolean orthogonal(List<Pt> points) {
        for (int i = 0; i + 1 < points.size(); i++) {
            Pt a = points.get(i);
            Pt b = points.get(i + 1);
            if ((a.x() == b.x()) == (a.y() == b.y())) {
                return false;
            }
        }
        return true;
    }

    static Stream<Arguments> exactRoutes() {
        return Stream.of(
                Arguments.of("cable wire (down) to a pole input (up) below and to the right: one channel midway",
                        p(300, 450), Direction.DOWN, p(638, 1650), Direction.UP, List.of(p(300, 1050), p(638, 1050))),
                Arguments.of("same x, enough room: a straight line needs no bends",
                        p(300, 450), Direction.DOWN, p(300, 1650), Direction.UP, List.of()),
                Arguments.of("both leave down: the channel runs below the lower stub",
                        p(300, 450), Direction.DOWN, p(638, 2550), Direction.DOWN, List.of(p(300, 2650), p(638, 2650))),
                Arguments.of("both leave up: the channel runs above the higher stub",
                        p(300, 1000), Direction.UP, p(638, 1000), Direction.UP, List.of(p(300, 900), p(638, 900))),
                Arguments.of("both leave up at different heights: channel above the higher one",
                        p(300, 1000), Direction.UP, p(638, 700), Direction.UP, List.of(p(300, 600), p(638, 600))),
                Arguments.of("stubs collide (end above start, start down, end up): four bends around a vertical channel",
                        p(300, 1000), Direction.DOWN, p(638, 500), Direction.UP,
                        List.of(p(300, 1100), p(469, 1100), p(469, 400), p(638, 400))),
                Arguments.of("collision with equal x: the vertical channel is pushed 2 stubs to the right",
                        p(300, 1000), Direction.DOWN, p(300, 500), Direction.UP,
                        List.of(p(300, 1100), p(500, 1100), p(500, 400), p(300, 400))),
                Arguments.of("exactly STUB apart: channel sits on the single shared line",
                        p(300, 450), Direction.DOWN, p(638, 650), Direction.UP, List.of(p(300, 550), p(638, 550))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("exactRoutes")
    void autoRouteGivesTheExactRoute(String name, Pt start, Direction sd, Pt end, Direction ed, List<Pt> expected) {
        assertThat(AutoRoute.autoRoute(start, sd, end, ed)).isEqualTo(expected);
    }

    @Test
    void autoRouteIsDeterministicAndDoesNotMutateItsInputs() {
        assertThat(AutoRoute.autoRoute(p(300, 450), Direction.DOWN, p(638, 1650), Direction.UP))
                .isEqualTo(AutoRoute.autoRoute(p(300, 450), Direction.DOWN, p(638, 1650), Direction.UP));
    }

    private static List<Object[]> grid() {
        int[] xs = {300, 301, 299, 400, 638, 2000};
        int[] ys = {450, 500, 549, 550, 551, 1000, 1650, 2550};
        Direction[] dirs = {Direction.UP, Direction.DOWN};
        List<Object[]> cases = new ArrayList<>();
        for (int sx : xs) {
            for (int sy : ys) {
                for (int ex : xs) {
                    for (int ey : ys) {
                        for (Direction sd : dirs) {
                            for (Direction ed : dirs) {
                                if (Math.abs(sy - ey) < 2 * Geometry.STUB) {
                                    continue; // terminals closer than two stubs are degenerate
                                }
                                cases.add(new Object[] {p(sx, sy), sd, p(ex, ey), ed});
                            }
                        }
                    }
                }
            }
        }
        return cases;
    }

    @Test
    void everyPairOfTerminalsGetsAtMostFourBendsAndAnOrthogonalPolyline() {
        List<String> bad = new ArrayList<>();
        for (Object[] c : grid()) {
            Pt s = (Pt) c[0];
            Pt e = (Pt) c[2];
            List<Pt> bends = AutoRoute.autoRoute(s, (Direction) c[1], e, (Direction) c[3]);
            List<Pt> all = new ArrayList<>();
            all.add(s);
            all.addAll(bends);
            all.add(e);
            if (bends.size() > 4 || !orthogonal(all)) {
                bad.add(s + " " + c[1] + " " + e + " " + c[3] + " " + bends);
            }
        }
        assertThat(bad).isEmpty();
    }

    @Test
    void theRouteLeavesTheStartInItsStubDirectionAndEntersTheEndFromItsStubSide() {
        List<String> bad = new ArrayList<>();
        for (Object[] c : grid()) {
            Pt s = (Pt) c[0];
            Pt e = (Pt) c[2];
            Direction sd = (Direction) c[1];
            Direction ed = (Direction) c[3];
            if (Math.abs(s.x() - e.x()) == 1) {
                continue; // see the dedicated 1-unit test below
            }
            List<Pt> bends = AutoRoute.autoRoute(s, sd, e, ed);
            if (bends.isEmpty()) {
                continue; // a straight vertical line has no stubs to keep
            }
            Pt first = bends.get(0);
            Pt last = bends.get(bends.size() - 1);
            boolean startOk = first.x() != s.x() || (sd == Direction.DOWN ? first.y() > s.y() : first.y() < s.y());
            boolean endOk = last.x() != e.x() || (ed == Direction.DOWN ? last.y() > e.y() : last.y() < e.y());
            if (!startOk || !endOk) {
                bad.add(s + " " + sd + " " + e + " " + ed + " " + bends);
            }
        }
        assertThat(bad).isEmpty();
    }

    @Test
    void theStartStubDirectionIsKeptWhenTheTerminalsAreOneUnitApartAndTheStubsCollide() {
        List<Pt> bends = AutoRoute.autoRoute(p(300, 1650), Direction.DOWN, p(299, 450), Direction.UP);
        Pt first = bends.get(0);
        assertThat(first.x() != 300 || first.y() > 1650).isTrue();
        List<Pt> all = new ArrayList<>(List.of(p(300, 1650)));
        all.addAll(bends);
        all.add(p(299, 450));
        assertThat(orthogonal(all)).isTrue();
    }

    @Test
    void theStubLengthIsKeptWhenTheTerminalsLeaveAwayFromEachOther() {
        List<Pt> bends = AutoRoute.autoRoute(p(300, 450), Direction.DOWN, p(638, 2550), Direction.DOWN);
        assertThat(bends.get(0).y() - 450).isGreaterThanOrEqualTo(Geometry.STUB);
    }

    @Test
    void horizontalContactsGetAnOrthogonalRouteToo() {
        // a rail-block contact entered from the left (end direction LEFT)
        List<Pt> bends = AutoRoute.autoRoute(p(638, 1300), Direction.DOWN, p(1625, 438), Direction.LEFT);
        List<Pt> all = new ArrayList<>(List.of(p(638, 1300)));
        all.addAll(bends);
        all.add(p(1625, 438));
        assertThat(bends).containsExactly(p(638, 1400), p(1525, 1400), p(1525, 438));
        assertThat(orthogonal(all)).isTrue();
    }

    @Test
    void simplifyRouteDropsDuplicateAndCollinearPointsAndExcludesStartAndEnd() {
        assertThat(AutoRoute.simplifyRoute(p(0, 0), List.of(p(0, 5), p(0, 5), p(0, 9), p(4, 9)), p(4, 20)))
                .containsExactly(p(0, 9), p(4, 9));
    }

    @Test
    void simplifyRouteKeepsRealCornersAndReturnsEmptyWhenNothingIsLeft() {
        assertThat(AutoRoute.simplifyRoute(p(0, 0), List.of(p(0, 5), p(3, 5)), p(3, 9))).containsExactly(p(0, 5), p(3, 5));
        assertThat(AutoRoute.simplifyRoute(p(0, 0), List.of(p(0, 4)), p(0, 9))).isEmpty();
    }

    @Test
    void simplifyRouteKeepsABacktrack() {
        // the route goes up and comes back: the turning point is not collinear in the travel direction
        assertThat(AutoRoute.simplifyRoute(p(0, 0), List.of(p(0, 10)), p(0, 5))).containsExactly(p(0, 10));
    }

    @Test
    void pointsAndRoutesCompareByValue() {
        assertThat(AutoRoute.samePt(p(1, 2), p(1, 2))).isTrue();
        assertThat(AutoRoute.samePt(p(1, 2), p(2, 1))).isFalse();
        assertThat(AutoRoute.routeEquals(List.of(p(1, 2)), List.of(p(1, 2)))).isTrue();
        assertThat(AutoRoute.routeEquals(List.of(p(1, 2)), List.of(p(1, 2), p(3, 3)))).isFalse();
        assertThat(AutoRoute.routeEquals(List.of(), List.of())).isTrue();
    }
}
