package com.example.english_app.service.league;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("LeagueCohortPlanner Unit Tests")
class LeagueCohortPlannerTest {

    private static List<Long> ids(int n) {
        return IntStream.rangeClosed(1, n).mapToObj(i -> (long) i).toList();
    }

    @Test
    @DisplayName("Danh sách rỗng không tạo nhóm nào")
    void empty() {
        assertTrue(LeagueCohortPlanner.split(List.of(), 30, 1L).isEmpty());
    }

    @Test
    @DisplayName("Đúng 30 người là một nhóm; 31 người chia hai nhóm 16 và 15")
    void boundaryAroundTargetSize() {
        assertEquals(1, LeagueCohortPlanner.split(ids(30), 30, 1L).size());

        List<List<Long>> thirtyOne = LeagueCohortPlanner.split(ids(31), 30, 1L);
        assertEquals(List.of(16, 15), thirtyOne.stream().map(List::size).toList());
    }

    @Test
    @DisplayName("Mọi học viên đúng một nhóm, không nhóm nào vượt cỡ mục tiêu, các nhóm chênh nhau tối đa 1 người")
    void everyoneAppearsOnceAndGroupsAreBalanced() {
        for (int n : new int[]{1, 7, 29, 30, 31, 59, 60, 61, 100, 1234}) {
            List<List<Long>> groups = LeagueCohortPlanner.split(ids(n), 30, 7L);

            List<Long> all = groups.stream().flatMap(List::stream).toList();
            assertEquals(n, all.size(), "n=" + n);
            assertEquals(n, new HashSet<>(all).size(), "n=" + n);
            int max = groups.stream().mapToInt(List::size).max().orElse(0);
            int min = groups.stream().mapToInt(List::size).min().orElse(0);
            assertTrue(max <= 30, "n=" + n);
            assertTrue(max - min <= 1, "n=" + n);
        }
    }

    @Test
    @DisplayName("Cùng seed cho cùng kết quả (chạy lại tuần không đổi nhóm); seed khác thì xáo khác")
    void deterministicPerSeed() {
        assertEquals(LeagueCohortPlanner.split(ids(90), 30, 42L), LeagueCohortPlanner.split(ids(90), 30, 42L));
        assertNotEquals(LeagueCohortPlanner.split(ids(90), 30, 42L), LeagueCohortPlanner.split(ids(90), 30, 43L));
    }

    @Test
    @DisplayName("Không làm thay đổi danh sách đầu vào")
    void doesNotMutateInput() {
        List<Long> input = ids(40);

        LeagueCohortPlanner.split(input, 30, 5L);

        assertEquals(ids(40), input);
    }
}
