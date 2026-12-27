package com.kanjimastery.backend.controller;

import com.kanjimastery.backend.AbstractIntegrationTest;
import com.kanjimastery.backend.model.CardState;
import com.kanjimastery.backend.model.JlptLevel;
import com.kanjimastery.backend.model.Kanji;
import com.kanjimastery.backend.model.QuizDirection;
import com.kanjimastery.backend.model.ReviewLog;
import com.kanjimastery.backend.model.ReviewRating;
import com.kanjimastery.backend.model.ReviewSource;
import com.kanjimastery.backend.model.Tag;
import com.kanjimastery.backend.model.User;
import com.kanjimastery.backend.repository.KanjiRepository;
import com.kanjimastery.backend.repository.ReviewLogRepository;
import com.kanjimastery.backend.repository.TagRepository;
import com.kanjimastery.backend.repository.UserRepository;
import com.kanjimastery.backend.service.StudyCalendar;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Vòng sửa từ sai trên PostgreSQL thật, qua HTTP như người học dùng: lịch sử trả lời qua nhiều ngày quyết định từ nào
 * vào trắc nghiệm, từ nào nghỉ, từ nào sang trang Từ khó; từ mới lấy theo thứ tự bài.
 */
@AutoConfigureMockMvc
class QuizMistakeLoopIT extends AbstractIntegrationTest {

    private static final String USERNAME = "mistake_loop_it";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private KanjiRepository kanjiRepository;
    @Autowired
    private TagRepository tagRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ReviewLogRepository reviewLogRepository;
    @Autowired
    private StudyCalendar calendar;

    private Long userId;
    private final List<Long> wordIds = new ArrayList<>();
    private final List<Long> tagIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        userId = userRepository.save(User.builder().username(USERNAME).email(USERNAME + "@test.local").passwordHash("x")
                .build()).getId();
    }

    @AfterEach
    void tearDown() {
        // ON DELETE CASCADE dọn luôn review_logs của người dùng thử.
        userRepository.deleteById(userId);
        kanjiRepository.deleteAllById(wordIds);
        tagRepository.deleteAllById(tagIds);
    }

    @Test
    @WithMockUser(username = USERNAME)
    void quiz_shouldRestStubbornWordsAndWordsDoneForToday_andHardWordsShouldListTheStubbornOnes() throws Exception {
        Tag lesson = lesson("BAI");
        Kanji stubborn = word("甲", "こう", lesson);
        Kanji doneToday = word("乙", "おつ", lesson);
        Kanji fixing = word("丙", "へい", lesson);
        List<Kanji> fresh = List.of(word("丁", "てい", lesson), word("戊", "ぼ", lesson), word("己", "き", lesson),
                word("庚", "かのえ", lesson));
        LocalDateTime today = calendar.startOfToday().plusMinutes(1);
        // Sai ở 3 ngày khác nhau: cứng đầu.
        answer(stubborn, today.minusDays(3), false);
        answer(stubborn, today.minusDays(2), false);
        answer(stubborn, today.minusDays(1), false);
        // Sai hôm qua, hôm nay đã trả lời đủ 5 lần: nghỉ tới mai.
        answer(doneToday, today.minusDays(1), false);
        for (int i = 0; i < 5; i++) {
            answer(doneToday, today.plusSeconds(i), false);
        }
        // Sai hôm qua, hôm nay chưa hỏi: đang sửa.
        answer(fixing, today.minusDays(1), false);

        mockMvc.perform(get("/api/v1/quiz/generate").param("tagId", lesson.getId().toString()).param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].kanjiId").value(containsInAnyOrder(fixing.getId().intValue(),
                        fresh.get(0).getId().intValue(), fresh.get(1).getId().intValue(),
                        fresh.get(2).getId().intValue(), fresh.get(3).getId().intValue())))
                .andExpect(jsonPath("$[?(@.kanjiId == " + fixing.getId() + ")].group").value(contains("FIXING")))
                .andExpect(jsonPath("$[?(@.kanjiId != " + fixing.getId() + ")].group").value(everyItem(is("NEW"))))
                .andExpect(jsonPath("$[*].retryAllowed").value(everyItem(is(true))));

        mockMvc.perform(get("/api/v1/srs/hard-words"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stubbornMissedDays").value(3))
                .andExpect(jsonPath("$.words[*].kanji.id").value(contains(stubborn.getId().intValue())))
                .andExpect(jsonPath("$.words[0].stubborn").value(true))
                .andExpect(jsonPath("$.words[0].missedDays").value(3))
                .andExpect(jsonPath("$.words[0].goodDaysNeeded").value(2));

        mockMvc.perform(get("/api/v1/quiz/generate").param("hardWords", "true").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].kanjiId").value(contains(stubborn.getId().intValue())));
    }

    @Test
    @WithMockUser(username = USERNAME)
    void quiz_shouldSayTheWordsAreDoneForToday_whenEveryWordRests() throws Exception {
        Tag lesson = lesson("NGHI");
        Kanji word = word("辛", "しん", lesson);
        LocalDateTime today = calendar.startOfToday().plusMinutes(1);
        answer(word, today.minusDays(1), false);
        answer(word, today, true);

        mockMvc.perform(get("/api/v1/quiz/generate").param("tagId", lesson.getId().toString()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/quiz/generate").param("tagId", lesson.getId().toString()).param("mode", "random"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].kanjiId").value(contains(word.getId().intValue())));
    }

    @Test
    @WithMockUser(username = USERNAME)
    void quiz_shouldTakeNewWordsInLessonOrder_notInTheOrderTheyWereAdded() throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        Tag second = tagRepository.save(Tag.builder().name("IT-THUTU-" + suffix + "-0002").build());
        tagIds.add(second.getId());
        Tag first = tagRepository.save(Tag.builder().name("IT-THUTU-" + suffix + "-0001").build());
        tagIds.add(first.getId());
        // Từ của bài sau được nhập trước (id nhỏ hơn).
        word("壬", "じん", second);
        word("癸", "みずのと", second);
        Kanji firstA = word("子", "ね", first);
        Kanji firstB = word("丑", "うし", first);

        mockMvc.perform(get("/api/v1/quiz/generate").param("tagIds", second.getId() + "," + first.getId())
                        .param("size", "2").param("mode", "new"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].kanjiId").value(containsInAnyOrder(firstA.getId().intValue(),
                        firstB.getId().intValue())))
                .andExpect(jsonPath("$[*].group").value(hasItem("NEW")));
    }

    private Tag lesson(String name) {
        Tag tag = tagRepository.save(Tag.builder().name("IT-SUA-" + name + "-" + System.nanoTime()).build());
        tagIds.add(tag.getId());
        return tag;
    }

    private Kanji word(String character, String reading, Tag lesson) {
        Kanji word = kanjiRepository.save(Kanji.builder().character(character + System.nanoTime() % 10_000)
                .reading(reading).meaning("nghĩa " + character).hanViet("").strokeCount(1)
                .jlptLevel(JlptLevel.N2).tags(Set.of(lesson)).build());
        wordIds.add(word.getId());
        return word;
    }

    private void answer(Kanji word, LocalDateTime at, boolean correct) {
        reviewLogRepository.save(ReviewLog.builder()
                .userId(userId)
                .kanjiId(word.getId())
                .source(ReviewSource.QUIZ)
                .direction(QuizDirection.KANJI_TO_READING)
                .correct(correct)
                .rating(correct ? ReviewRating.GOOD : ReviewRating.AGAIN)
                .stateBefore(CardState.NEW)
                .scheduled(false)
                .reviewedAt(at)
                .build());
    }
}
