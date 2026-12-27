package com.kanjimastery.backend.controller;

import com.kanjimastery.backend.AbstractIntegrationTest;
import com.kanjimastery.backend.model.JlptLevel;
import com.kanjimastery.backend.model.Kanji;
import com.kanjimastery.backend.model.Sm2State;
import com.kanjimastery.backend.model.Tag;
import com.kanjimastery.backend.model.User;
import com.kanjimastery.backend.model.UserKanjiSrs;
import com.kanjimastery.backend.repository.KanjiRepository;
import com.kanjimastery.backend.repository.TagRepository;
import com.kanjimastery.backend.repository.UserKanjiSrsRepository;
import com.kanjimastery.backend.repository.UserRepository;
import com.kanjimastery.backend.service.LessonSelection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Chọn nhiều bài trên PostgreSQL thật, qua HTTP như người học dùng: từ nằm ở hai bài đã chọn chỉ tính một lần; trạng
 * thái ôn và phiên ôn thẻ đến hạn chỉ tính các bài đã chọn; quá giới hạn số bài thì báo lỗi.
 */
@AutoConfigureMockMvc
class LessonSelectionIT extends AbstractIntegrationTest {

    private static final String USERNAME = "lesson_pick_it";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private KanjiRepository kanjiRepository;
    @Autowired
    private TagRepository tagRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private UserKanjiSrsRepository srsRepository;

    private Long userId;
    private Tag first;
    private Tag second;
    private final List<Long> wordIds = new ArrayList<>();
    private Kanji onlyFirst;
    private Kanji both;
    private Kanji onlySecond;
    private Kanji elsewhere;

    @BeforeEach
    void setUp() {
        String suffix = String.valueOf(System.nanoTime());
        userId = userRepository.save(User.builder().username(USERNAME).email(USERNAME + "@test.local").passwordHash("x")
                .build()).getId();
        first = tagRepository.save(Tag.builder().name("IT-CHON-A-" + suffix).build());
        second = tagRepository.save(Tag.builder().name("IT-CHON-B-" + suffix).build());
        onlyFirst = word("甲", Set.of(first));
        both = word("乙", Set.of(first, second));
        onlySecond = word("丙", Set.of(second));
        elsewhere = word("丁", Set.of());
        LocalDateTime now = LocalDateTime.now();
        card(onlyFirst, now.minusHours(1));
        card(both, now.plusDays(3));
        card(elsewhere, now.minusHours(1));
    }

    @AfterEach
    void tearDown() {
        userRepository.deleteById(userId);
        kanjiRepository.deleteAllById(wordIds);
        tagRepository.deleteAllById(List.of(first.getId(), second.getId()));
    }

    @Test
    @WithMockUser(username = USERNAME)
    void words_shouldCountAWordInTwoChosenLessonsOnce() throws Exception {
        mockMvc.perform(get("/api/v1/kanji").param("tagIds", ids()).param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[*].id").value(containsInAnyOrder(
                        onlyFirst.getId().intValue(), both.getId().intValue(), onlySecond.getId().intValue())));
    }

    @Test
    @WithMockUser(username = USERNAME)
    void reviewStatus_andDueCards_shouldOnlyCountTheChosenLessons() throws Exception {
        mockMvc.perform(get("/api/v1/srs/cards/status").param("tagIds", ids()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalWords").value(3))
                .andExpect(jsonPath("$.inReview").value(2))
                .andExpect(jsonPath("$.dueNow").value(1));

        mockMvc.perform(get("/api/v1/srs/daily-cards").param("tagIds", ids()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].kanji.id").value(onlyFirst.getId().intValue()));
    }

    @Test
    @WithMockUser(username = USERNAME)
    void tooManyLessons_shouldBeRefused() throws Exception {
        String tooMany = LongStream.rangeClosed(1, LessonSelection.MAX_LESSONS + 1).mapToObj(String::valueOf)
                .collect(Collectors.joining(","));

        mockMvc.perform(get("/api/v1/kanji").param("tagIds", tooMany)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/srs/daily-cards").param("tagIds", tooMany)).andExpect(status().isBadRequest());
    }

    private String ids() {
        return first.getId() + "," + second.getId();
    }

    private Kanji word(String character, Set<Tag> tags) {
        Kanji word = kanjiRepository.save(Kanji.builder().character(character + System.nanoTime() % 10_000)
                .reading("よみ").meaning("nghĩa").hanViet("").strokeCount(1).jlptLevel(JlptLevel.N2).tags(tags).build());
        wordIds.add(word.getId());
        return word;
    }

    private void card(Kanji word, LocalDateTime nextReviewAt) {
        srsRepository.save(UserKanjiSrs.builder().userId(userId).kanjiId(word.getId())
                .sm2(new Sm2State(1, new BigDecimal("2.50"))).reviewIntervalDays(1)
                .nextReviewAt(nextReviewAt).lastReviewedAt(nextReviewAt.minusDays(1)).build());
    }
}
