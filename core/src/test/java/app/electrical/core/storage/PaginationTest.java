package app.electrical.core.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class PaginationTest {

    private static final List<Integer> ITEMS = IntStream.rangeClosed(1, 7).boxed().toList();

    @Test
    void thereIsAlwaysAtLeastOnePage() {
        assertThat(Pagination.pageCount(0, 3)).isEqualTo(1);
        assertThat(Pagination.pageCount(3, 3)).isEqualTo(1);
        assertThat(Pagination.pageCount(4, 3)).isEqualTo(2);
        assertThat(Pagination.pageCount(7, 3)).isEqualTo(3);
    }

    @Test
    void sliceReturnsThePage() {
        assertThat(Pagination.slice(ITEMS, 1, 3)).containsExactly(1, 2, 3);
        assertThat(Pagination.slice(ITEMS, 3, 3)).containsExactly(7);
    }

    @Test
    void aPagePastTheEndIsClampedToTheLastOne() {
        assertThat(Pagination.slice(ITEMS, 9, 3)).containsExactly(7);
        assertThat(Pagination.clamp(9, 7, 3)).isEqualTo(3);
        assertThat(Pagination.clamp(0, 7, 3)).isEqualTo(1);
        assertThat(Pagination.slice(List.<Integer>of(), 4, 3)).isEmpty();
    }
}
