package com.kanjimastery.backend.service;

import com.kanjimastery.backend.config.SrsProperties;
import com.kanjimastery.backend.model.QuizDirection;
import com.kanjimastery.backend.model.ReviewSource;
import com.kanjimastery.backend.repository.ReviewLogRepository;
import com.kanjimastery.backend.repository.ReviewLogRepository.WordAnswer;
import com.kanjimastery.backend.repository.ReviewLogRepository.WordDirectionStats;
import com.kanjimastery.backend.repository.UserKanjiSrsRepository;
import com.kanjimastery.backend.service.MistakeTracker.Stage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LearnerHistoryServiceTest {

    private static final Long USER_ID = 7L;
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    /** 10 giờ sáng 10/12: ngày học 10/12 bắt đầu lúc 4 giờ sáng. */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 10, 0);
    private static final List<ReviewSource> QUIZ_AND_FLASHCARD = List.of(ReviewSource.QUIZ, ReviewSource.FLASHCARD);

    @Mock
    private UserKanjiSrsRepository srsRepository;
    @Mock
    private ReviewLogRepository reviewLogRepository;

    private LearnerHistoryService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(VIETNAM).toInstant(), VIETNAM);
        service = new LearnerHistoryService(srsRepository, reviewLogRepository, new StudyCalendar(new SrsProperties(), clock));
    }

    @Test
    void load_shouldGroupAnswersByStudyDay_whichStartsAtFourInTheMorning() {
        // Sai lúc 3 giờ rưỡi sáng là sai của ngày học hôm trước: chỉ 2 ngày sai (8/12, 9/12), chưa thành cứng đầu.
        when(reviewLogRepository.answersSince(eq(USER_ID), eq(List.of(1L)), any(), eq(QUIZ_AND_FLASHCARD)))
                .thenReturn(List.of(
                        answer(1L, LocalDateTime.of(2026, 12, 8, 10, 0), false),
                        answer(1L, LocalDateTime.of(2026, 12, 9, 3, 30), false),
                        answer(1L, LocalDateTime.of(2026, 12, 10, 3, 30), false)));

        MistakeTracker.Status status = service.load(USER_ID, List.of(1L)).status(1L);

        assertThat(status.stage()).isEqualTo(Stage.FIXING);
        assertThat(status.missedDays()).isEqualTo(2);
        assertThat(status.answersToday()).isZero();
    }

    @Test
    void load_shouldReadQuizAndFlashcardAnswersOfTheLastSixtyStudyDays() {
        service.load(USER_ID, List.of(1L));

        // Hôm nay 10/12 là ngày thứ 60: tính từ 4 giờ sáng 12/10.
        verify(reviewLogRepository).answersSince(USER_ID, List.of(1L), LocalDateTime.of(2026, 10, 12, 4, 0),
                QUIZ_AND_FLASHCARD);
    }

    @Test
    void load_shouldKnowTheLatestAnswer_overEveryDirection() {
        when(reviewLogRepository.wordDirectionStats(USER_ID, List.of(1L, 2L))).thenReturn(List.of(
                directionStats(1L, QuizDirection.KANJI_TO_READING, LocalDateTime.of(2026, 12, 1, 9, 0)),
                directionStats(1L, null, LocalDateTime.of(2026, 12, 5, 9, 0))));

        LearnerHistory history = service.load(USER_ID, List.of(1L, 2L));

        assertThat(history.lastAnsweredAt(1L)).isEqualTo(LocalDateTime.of(2026, 12, 5, 9, 0));
        assertThat(history.isNew(1L)).isFalse();
        assertThat(history.isNew(2L)).isTrue();
    }

    @Test
    void answersToday_shouldCountTodaysAnswersOfEachWord() {
        when(reviewLogRepository.answersSince(USER_ID, List.of(1L, 2L, 3L), LocalDateTime.of(2026, 12, 10, 4, 0),
                QUIZ_AND_FLASHCARD)).thenReturn(List.of(
                answer(1L, NOW.minusHours(2), false),
                answer(1L, NOW.minusHours(1), true),
                answer(2L, NOW.minusHours(1), true)));

        assertThat(service.answersToday(USER_ID, List.of(1L, 2L, 3L))).containsOnly(entry(1L, 2), entry(2L, 1));
    }

    @Test
    void stubbornWords_shouldKeepOnlyStubbornWords_newestFirst() {
        when(reviewLogRepository.answersOfMissedWordsSince(eq(USER_ID), any(), eq(QUIZ_AND_FLASHCARD)))
                .thenReturn(List.of(
                        answer(1L, LocalDateTime.of(2026, 12, 1, 9, 0), false),
                        answer(1L, LocalDateTime.of(2026, 12, 2, 9, 0), false),
                        answer(1L, LocalDateTime.of(2026, 12, 3, 9, 0), false),
                        answer(2L, LocalDateTime.of(2026, 12, 5, 9, 0), false),
                        answer(2L, LocalDateTime.of(2026, 12, 6, 9, 0), false),
                        answer(2L, LocalDateTime.of(2026, 12, 7, 9, 0), false),
                        answer(3L, LocalDateTime.of(2026, 12, 9, 9, 0), false)));

        assertThat(service.stubbornWords(USER_ID).keySet()).containsExactly(2L, 1L);
    }

    private static WordAnswer answer(Long kanjiId, LocalDateTime reviewedAt, boolean correct) {
        return new WordAnswer() {
            @Override
            public Long getKanjiId() {
                return kanjiId;
            }

            @Override
            public LocalDateTime getReviewedAt() {
                return reviewedAt;
            }

            @Override
            public Boolean getCorrect() {
                return correct;
            }
        };
    }

    private static WordDirectionStats directionStats(Long kanjiId, QuizDirection direction, LocalDateTime lastAnsweredAt) {
        return new WordDirectionStats() {
            @Override
            public Long getKanjiId() {
                return kanjiId;
            }

            @Override
            public QuizDirection getDirection() {
                return direction;
            }

            @Override
            public long getAnswers() {
                return 1;
            }

            @Override
            public long getErrors() {
                return 0;
            }

            @Override
            public LocalDateTime getLastAnsweredAt() {
                return lastAnsweredAt;
            }
        };
    }
}
