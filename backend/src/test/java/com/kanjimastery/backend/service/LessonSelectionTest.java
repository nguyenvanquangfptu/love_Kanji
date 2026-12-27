package com.kanjimastery.backend.service;

import com.kanjimastery.backend.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Danh sách bài người học chọn cùng lúc: bỏ trùng, bỏ null, giới hạn số bài. */
class LessonSelectionTest {

    @Test
    void of_shouldKeepEachLessonOnce_inTheOrderChosen() {
        assertThat(LessonSelection.of(Arrays.asList(3L, 1L, 3L, null, 2L))).containsExactly(3L, 1L, 2L);
        assertThat(LessonSelection.of(null)).isEmpty();
        assertThat(LessonSelection.of(List.of())).isEmpty();
    }

    @Test
    void of_shouldRefuseMoreLessonsThanTheLimit() {
        List<Long> limit = LongStream.rangeClosed(1, LessonSelection.MAX_LESSONS).boxed().toList();
        assertThat(LessonSelection.of(limit)).hasSize(LessonSelection.MAX_LESSONS);

        List<Long> tooMany = LongStream.rangeClosed(1, LessonSelection.MAX_LESSONS + 1).boxed().toList();
        assertThatThrownBy(() -> LessonSelection.of(tooMany)).isInstanceOf(BadRequestException.class)
                .hasMessageContaining(String.valueOf(LessonSelection.MAX_LESSONS));
    }
}
