package com.kanjimastery.backend.service;

import com.kanjimastery.backend.exception.BadRequestException;
import com.kanjimastery.backend.model.FsrsState;
import com.kanjimastery.backend.model.Sm2State;
import com.kanjimastery.backend.model.QuizDirection;
import com.kanjimastery.backend.config.SrsProperties;
import com.kanjimastery.backend.dto.AddSrsCardsResponse;
import com.kanjimastery.backend.dto.DailyCardResponse;
import com.kanjimastery.backend.dto.DailyPlanResponse;
import com.kanjimastery.backend.dto.HardWordsResponse;
import com.kanjimastery.backend.dto.ReviewRequest;
import com.kanjimastery.backend.dto.SrsTagStatusResponse;
import com.kanjimastery.backend.exception.ResourceNotFoundException;
import com.kanjimastery.backend.model.CardState;
import com.kanjimastery.backend.model.Kanji;
import com.kanjimastery.backend.model.ReviewLog;
import com.kanjimastery.backend.model.ReviewRating;
import com.kanjimastery.backend.model.ReviewSource;
import com.kanjimastery.backend.model.SchedulerType;
import com.kanjimastery.backend.model.UserKanjiSrs;
import com.kanjimastery.backend.repository.KanjiRepository;
import com.kanjimastery.backend.repository.ReviewLogRepository;
import com.kanjimastery.backend.repository.UserKanjiSrsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SrsServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long KANJI_ID = 42L;

    @Mock
    private UserKanjiSrsRepository srsRepository;

    @Mock
    private KanjiRepository kanjiRepository;

    @Mock
    private ReviewLogRepository reviewLogRepository;

    @Spy
    private SrsProperties srsProperties = new SrsProperties();

    @Mock
    private StudyPlanService studyPlanService;

    @Spy
    private StudyCalendar calendar = new StudyCalendar(new SrsProperties(), Clock.systemDefaultZone());

    @Spy
    private CardScheduler cardScheduler = new CardScheduler(new SrsCalculatorService(), calendar);

    @Mock
    private LearningProfileService learningProfileService;

    @Mock
    private LearnerHistoryService learnerHistoryService;

    @InjectMocks
    private SrsService srsService;

    @BeforeEach
    void scheduleWithSm2ByDefault() {
        lenient().when(learningProfileService.scheduling(anyLong())).thenReturn(SchedulingSettings.DEFAULT);
    }

    @Test
    void addCards_shouldDeduplicateIdsAndReportAlreadyInReview() {
        Set<Long> uniqueIds = Set.of(1L, 2L, 3L, 999L);
        // id 999 không tồn tại -> chỉ 3 từ hợp lệ; trong đó 1 từ đã có trong lịch ôn nên chỉ thêm được 2.
        when(kanjiRepository.countByIdIn(uniqueIds)).thenReturn(3L);
        when(srsRepository.insertCardsIfAbsent(eq(7L), eq(uniqueIds), any())).thenReturn(2);

        AddSrsCardsResponse result = srsService.addCards(7L, List.of(1L, 2L, 2L, 3L, 999L));

        assertThat(result.getAdded()).isEqualTo(2);
        assertThat(result.getAlreadyInReview()).isEqualTo(1);
        verify(srsRepository).insertCardsIfAbsent(eq(7L), eq(uniqueIds), any());
    }

    @Test
    void addCards_shouldReportAllExisting_whenEveryWordIsAlreadyInReview() {
        when(kanjiRepository.countByIdIn(Set.of(5L, 6L))).thenReturn(2L);
        when(srsRepository.insertCardsIfAbsent(eq(7L), eq(Set.of(5L, 6L)), any())).thenReturn(0);

        AddSrsCardsResponse result = srsService.addCards(7L, List.of(5L, 6L));

        assertThat(result.getAdded()).isZero();
        assertThat(result.getAlreadyInReview()).isEqualTo(2);
    }

    @Test
    void getTagStatus_shouldReturnWordCountCardsInReviewAndDueCards() {
        when(kanjiRepository.countDistinctByTagIds(List.of(4L))).thenReturn(43L);
        when(srsRepository.countInReviewByTags(7L, List.of(4L))).thenReturn(12L);
        when(srsRepository.countDueByTags(eq(7L), eq(List.of(4L)), any())).thenReturn(5L);

        SrsTagStatusResponse result = srsService.getTagStatus(7L, 4L);

        assertThat(result.getTotalWords()).isEqualTo(43);
        assertThat(result.getInReview()).isEqualTo(12);
        assertThat(result.getDueNow()).isEqualTo(5);
    }

    @Test
    void getLessonsStatus_shouldCountSeveralLessonsOnce_andRefuseAnEmptyOrTooLargeSelection() {
        when(kanjiRepository.countDistinctByTagIds(List.of(4L, 5L))).thenReturn(7L);

        assertThat(srsService.getLessonsStatus(7L, List.of(4L, 5L, 4L)).getTotalWords()).isEqualTo(7);
        assertThatThrownBy(() -> srsService.getLessonsStatus(7L, List.of())).isInstanceOf(BadRequestException.class);
        List<Long> tooMany = java.util.stream.LongStream.rangeClosed(1, LessonSelection.MAX_LESSONS + 1).boxed().toList();
        assertThatThrownBy(() -> srsService.getLessonsStatus(7L, tooMany)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void submitReview_shouldScheduleFirstReviewAndLogItAsNewCard() {
        when(kanjiRepository.existsById(KANJI_ID)).thenReturn(true);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.empty());
        givenSaveReturnsCard();

        srsService.submitReview(USER_ID, reviewRequest(ReviewRating.GOOD, 70_000));

        UserKanjiSrs saved = savedCard();
        assertThat(saved.getRepetitionCount()).isEqualTo(1);
        assertThat(saved.getReviewIntervalDays()).isEqualTo(1);
        assertThat(saved.getLapseCount()).isZero();

        ReviewLog log = savedLog();
        assertThat(log.getSource()).isEqualTo(ReviewSource.FLASHCARD);
        assertThat(log.getDirection()).isNull();
        assertThat(log.getCorrect()).isTrue();
        assertThat(log.getRating()).isEqualTo(ReviewRating.GOOD);
        assertThat(log.getStateBefore()).isEqualTo(CardState.NEW);
        assertThat(log.getEfBefore()).isNull();
        assertThat(log.getIntervalBefore()).isNull();
        assertThat(log.getCardExistedBefore()).isFalse();
        assertThat(log.getNextReviewBefore()).isNull();
        assertThat(log.getScheduled()).isTrue();
        // 70 giây là đã rời máy, không phải thời gian nhớ lại.
        assertThat(log.getResponseMs()).isNull();
    }

    @Test
    void submitReview_shouldLogAReverseCard_asRecallWord() {
        when(kanjiRepository.existsById(KANJI_ID)).thenReturn(true);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.empty());
        givenSaveReturnsCard();
        ReviewRequest request = reviewRequest(ReviewRating.GOOD, 4_000);
        request.setReverse(true);

        srsService.submitReview(USER_ID, request);

        ReviewLog log = savedLog();
        assertThat(log.getSource()).isEqualTo(ReviewSource.FLASHCARD);
        assertThat(log.getDirection()).isEqualTo(QuizDirection.RECALL_WORD);
        assertThat(savedCard().getRepetitionCount()).as("chấm như thẻ thường").isEqualTo(1);
    }

    @Test
    void submitReview_shouldResetCardOnAgainAndLogStateBeforeTheLapse() {
        UserKanjiSrs card = card(3, "2.50", 15, LocalDateTime.now().minusHours(1));
        when(kanjiRepository.existsById(KANJI_ID)).thenReturn(true);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.of(card));
        givenSaveReturnsCard();

        srsService.submitReview(USER_ID, reviewRequest(ReviewRating.AGAIN, 2_500));

        assertThat(card.getRepetitionCount()).isZero();
        assertThat(card.getReviewIntervalDays()).isEqualTo(1);

        assertThat(card.getLapseCount()).isEqualTo(1);

        ReviewLog log = savedLog();
        assertThat(log.getCorrect()).isFalse();
        assertThat(log.getStateBefore()).isEqualTo(CardState.REVIEW);
        assertThat(log.getEfBefore()).isEqualByComparingTo("2.50");
        assertThat(log.getIntervalBefore()).isEqualTo(15);
        assertThat(log.getResponseMs()).isEqualTo(2_500);
    }

    @Test
    void submitReview_shouldLogTheWholeCardStateBefore_soTheRatingCanBeUndone() {
        LocalDateTime due = LocalDateTime.now().minusHours(1);
        UserKanjiSrs card = card(3, "2.36", 15, due);
        card.setLapseCount(2);
        card.setFsrs(new FsrsState(14.5, 6.25));
        LocalDateTime lastReviewed = card.getLastReviewedAt();
        when(kanjiRepository.existsById(KANJI_ID)).thenReturn(true);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.of(card));
        givenSaveReturnsCard();

        srsService.submitReview(USER_ID, reviewRequest(ReviewRating.AGAIN, 2_500));

        ReviewLog log = savedLog();
        assertThat(log.getCardExistedBefore()).isTrue();
        assertThat(log.getRepetitionBefore()).isEqualTo(3);
        assertThat(log.getEfBefore()).isEqualByComparingTo("2.36");
        assertThat(log.getIntervalBefore()).isEqualTo(15);
        assertThat(log.getLapsesBefore()).isEqualTo(2);
        assertThat(log.getNextReviewBefore()).isEqualTo(due);
        assertThat(log.getLastReviewedBefore()).isEqualTo(lastReviewed);
        assertThat(log.getStabilityBefore()).isEqualTo(14.5);
        assertThat(log.getDifficultyBefore()).isEqualTo(6.25);
    }

    @Test
    void undoReview_shouldPutTheCardBackExactlyAsItWasBeforeTheRating_keepingTheNote() {
        LocalDateTime due = LocalDateTime.now().minusHours(1);
        UserKanjiSrs card = card(3, "2.36", 15, due);
        card.setLapseCount(2);
        card.setFsrs(new FsrsState(14.5, 6.25));
        LocalDateTime lastReviewed = card.getLastReviewedAt();
        when(kanjiRepository.existsById(KANJI_ID)).thenReturn(true);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.of(card));
        givenSaveReturnsCard();
        srsService.submitReview(USER_ID, reviewRequest(ReviewRating.AGAIN, 2_500));
        ReviewLog rating = savedLog();
        card.setPersonalNote("viết sau khi chấm");
        when(reviewLogRepository.findFirstByUserIdAndKanjiIdOrderByReviewedAtDescIdDesc(USER_ID, KANJI_ID))
                .thenReturn(Optional.of(rating));

        srsService.undoReview(USER_ID, KANJI_ID);

        assertThat(card.getRepetitionCount()).isEqualTo(3);
        assertThat(card.getEasinessFactor()).isEqualByComparingTo("2.36");
        assertThat(card.getReviewIntervalDays()).isEqualTo(15);
        assertThat(card.getNextReviewAt()).isEqualTo(due);
        assertThat(card.getLastReviewedAt()).isEqualTo(lastReviewed);
        assertThat(card.getLapseCount()).isEqualTo(2);
        assertThat(card.getStability()).isEqualTo(14.5);
        assertThat(card.getDifficulty()).isEqualTo(6.25);
        assertThat(card.getPersonalNote()).isEqualTo("viết sau khi chấm");
        verify(reviewLogRepository).delete(rating);
    }

    @Test
    void undoReview_shouldRemoveTheCard_whenTheRatingIsWhatPutTheWordInReview() {
        UserKanjiSrs card = card(1, "2.50", 1, LocalDateTime.now().plusDays(1));
        ReviewLog rating = flashcardLog(LocalDateTime.now().minusMinutes(1)).cardExistedBefore(false).build();
        when(reviewLogRepository.findFirstByUserIdAndKanjiIdOrderByReviewedAtDescIdDesc(USER_ID, KANJI_ID))
                .thenReturn(Optional.of(rating));
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.of(card));

        srsService.undoReview(USER_ID, KANJI_ID);

        verify(srsRepository).delete(card);
        verify(reviewLogRepository).delete(rating);
    }

    @Test
    void undoReview_shouldRefuse_whenTheRatingIsNoLongerTheWordsLastAnswer_orTooOld_orFromBeforeUndoExisted() {
        LocalDateTime now = LocalDateTime.now();
        List<ReviewLog> refused = List.of(
                // Đã làm trắc nghiệm từ này sau lần chấm.
                flashcardLog(now.minusMinutes(1)).source(ReviewSource.QUIZ).cardExistedBefore(true).build(),
                flashcardLog(now.minusMinutes(31)).cardExistedBefore(true).build(),
                // Ghi trước V36.
                flashcardLog(now.minusMinutes(1)).build());
        for (ReviewLog last : refused) {
            when(reviewLogRepository.findFirstByUserIdAndKanjiIdOrderByReviewedAtDescIdDesc(USER_ID, KANJI_ID))
                    .thenReturn(Optional.of(last));

            assertThatThrownBy(() -> srsService.undoReview(USER_ID, KANJI_ID)).isInstanceOf(BadRequestException.class);
        }
        when(reviewLogRepository.findFirstByUserIdAndKanjiIdOrderByReviewedAtDescIdDesc(USER_ID, KANJI_ID))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> srsService.undoReview(USER_ID, KANJI_ID)).isInstanceOf(BadRequestException.class);
        verify(srsRepository, never()).save(any());
        verify(srsRepository, never()).delete(any());
        verify(reviewLogRepository, never()).delete(any());
    }

    @Test
    void submitReview_shouldStartTheFsrsMemory_onAWordsFirstReview() {
        when(kanjiRepository.existsById(KANJI_ID)).thenReturn(true);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.empty());
        givenSaveReturnsCard();

        srsService.submitReview(USER_ID, reviewRequest(ReviewRating.GOOD, 2_000));

        UserKanjiSrs saved = savedCard();
        assertThat(saved.getStability()).isEqualTo(Fsrs.DEFAULT_PARAMETERS[2]);
        assertThat(saved.getDifficulty()).isCloseTo(2.1175, within(1e-3));
        assertThat(savedLog().getRetrievability()).isNull();
    }

    @Test
    void submitReview_shouldGrowTheFsrsMemory_andLogThePredictedRecall() {
        LocalDateTime now = LocalDateTime.now();
        UserKanjiSrs card = UserKanjiSrs.builder().userId(USER_ID).kanjiId(KANJI_ID)
                .sm2(new Sm2State(3, new BigDecimal("2.40")))
                .reviewIntervalDays(10).nextReviewAt(now)
                .lastReviewedAt(now.minusDays(10)).fsrs(new FsrsState(10.0, 5.0)).build();
        when(kanjiRepository.existsById(KANJI_ID)).thenReturn(true);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.of(card));
        givenSaveReturnsCard();

        srsService.submitReview(USER_ID, reviewRequest(ReviewRating.GOOD, 2_000));

        // Độ ổn định 10 ngày, ôn đúng sau 10 ngày: FSRS dự đoán nhớ 90%; nhớ được thì độ ổn định tăng.
        assertThat(savedLog().getRetrievability()).isCloseTo(0.9, within(1e-9));
        assertThat(card.getStability()).isGreaterThan(10.0);
    }

    @Test
    void submitReview_shouldEstimateTheFsrsMemoryFromSm2_forACardReviewedBeforeFsrs() {
        LocalDateTime now = LocalDateTime.now();
        UserKanjiSrs card = UserKanjiSrs.builder().userId(USER_ID).kanjiId(KANJI_ID)
                .sm2(new Sm2State(3, new BigDecimal("2.50")))
                .reviewIntervalDays(15).nextReviewAt(now)
                .lastReviewedAt(now.minusDays(15)).build();
        when(kanjiRepository.existsById(KANJI_ID)).thenReturn(true);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.of(card));
        givenSaveReturnsCard();

        srsService.submitReview(USER_ID, reviewRequest(ReviewRating.GOOD, 2_000));

        // Ước lượng: độ ổn định = khoảng ôn SM-2 (15 ngày) nên ôn đúng hạn được dự đoán nhớ 90%.
        assertThat(savedLog().getRetrievability()).isCloseTo(0.9, within(1e-9));
        assertThat(card.getStability()).isGreaterThan(15.0);
        assertThat(card.getDifficulty()).isLessThan(3.0);
    }

    @Test
    void submitReview_shouldScheduleWithFsrs_whenTheLearnerChoseIt() {
        givenScheduling(SchedulerType.FSRS, 0.9);
        when(kanjiRepository.existsById(KANJI_ID)).thenReturn(true);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.empty());
        givenSaveReturnsCard();

        srsService.submitReview(USER_ID, reviewRequest(ReviewRating.GOOD, 2_000));

        // "Nhớ" lần đầu cho độ ổn định 2,3 ngày: giữ tỉ lệ nhớ 90% thì 2 ngày sau mới ôn (SM-2 là 1 ngày).
        UserKanjiSrs saved = savedCard();
        assertThat(saved.getReviewIntervalDays()).isEqualTo(2);
        assertThat(saved.getNextReviewAt())
                .isEqualTo(calendar.startOf(calendar.dayOf(saved.getLastReviewedAt()).plusDays(2)));
        // SM-2 vẫn chạy song song, đổi lại lúc nào cũng được.
        assertThat(saved.getRepetitionCount()).isEqualTo(1);
        assertThat(saved.getEasinessFactor()).isEqualByComparingTo("2.50");
    }

    @Test
    void submitReview_shouldMakeTheCardDueFromTheStartOfTheStudyDayItIsDueOn() {
        when(kanjiRepository.existsById(KANJI_ID)).thenReturn(true);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.empty());
        givenSaveReturnsCard();

        srsService.submitReview(USER_ID, reviewRequest(ReviewRating.GOOD, 2_000));

        // Hẹn 1 ngày: đến hạn từ 4 giờ sáng ngày học kế tiếp chứ không phải đúng 24 giờ sau - mai học sớm hơn giờ hôm
        // nay thì thẻ vẫn có trong phiên.
        UserKanjiSrs saved = savedCard();
        assertThat(saved.getNextReviewAt())
                .isEqualTo(calendar.startOf(calendar.dayOf(saved.getLastReviewedAt()).plusDays(1)))
                .isBeforeOrEqualTo(saved.getLastReviewedAt().plusDays(1));
    }

    @Test
    void submitReview_shouldSpaceReviewsFurther_whenTheLearnerAcceptsForgettingMore() {
        givenScheduling(SchedulerType.FSRS, 0.8);
        when(kanjiRepository.existsById(KANJI_ID)).thenReturn(true);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.empty());
        givenSaveReturnsCard();

        srsService.submitReview(USER_ID, reviewRequest(ReviewRating.GOOD, 2_000));

        // Cùng độ ổn định 2,3 ngày, chấp nhận nhớ 80% thì giãn tới 8 ngày.
        assertThat(savedCard().getReviewIntervalDays()).isEqualTo(8);
    }

    @Test
    void submitReview_shouldUseTheLearnersOwnMemoryModel_onceItWasOptimized() {
        // Người này nhớ từ mới lâu hơn người học nói chung: chấm "Nhớ" lần đầu là còn nhớ 90% sau 5 ngày.
        givenScheduling(SchedulerType.FSRS, 0.9, Fsrs.withInitialStabilities(new double[]{0.5, 1.5, 5, 12}));
        when(kanjiRepository.existsById(KANJI_ID)).thenReturn(true);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.empty());
        givenSaveReturnsCard();

        srsService.submitReview(USER_ID, reviewRequest(ReviewRating.GOOD, 2_000));

        UserKanjiSrs saved = savedCard();
        assertThat(saved.getStability()).isEqualTo(5);
        assertThat(saved.getReviewIntervalDays()).isEqualTo(5);
    }

    @Test
    void submitReview_shouldLogRelearning_whenCardWasForgottenLastTime() {
        UserKanjiSrs card = card(0, "2.18", 1, LocalDateTime.now().minusMinutes(5));
        when(kanjiRepository.existsById(KANJI_ID)).thenReturn(true);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.of(card));
        givenSaveReturnsCard();

        srsService.submitReview(USER_ID, reviewRequest(ReviewRating.HARD, null));

        assertThat(savedLog().getStateBefore()).isEqualTo(CardState.RELEARNING);
    }

    @Test
    void recordQuizAnswer_shouldAddTheWordAsSeenAndDueNow_whenWrongAndNotInReview() {
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.empty());

        Optional<LocalDateTime> next = srsService.recordQuizAnswer(USER_ID, KANJI_ID, quizAnswer(false, ReviewRating.AGAIN));

        assertThat(next).isPresent();
        verify(srsRepository).insertSeenCardIfAbsent(USER_ID, KANJI_ID, next.get());
        verify(srsRepository, never()).save(any());
        ReviewLog log = savedLog();
        assertThat(log.getScheduled()).isFalse();
        assertThat(log.getStateBefore()).isEqualTo(CardState.NEW);
        assertThat(log.getChosenAnswer()).isEqualTo("あく");
    }

    @Test
    void recordQuizAnswer_shouldOnlyLog_whenCorrectAndNotInReview() {
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.empty());

        Optional<LocalDateTime> next = srsService.recordQuizAnswer(USER_ID, KANJI_ID, quizAnswer(true, ReviewRating.EASY));

        assertThat(next).isEmpty();
        verify(srsRepository, never()).insertSeenCardIfAbsent(anyLong(), anyLong(), any());
        verify(srsRepository, never()).save(any());
        assertThat(savedLog().getScheduled()).isFalse();
    }

    @Test
    void recordQuizAnswer_shouldRelearnWord_whenWrongEvenIfNotDue() {
        UserKanjiSrs card = card(4, "2.60", 20, LocalDateTime.now().plusDays(10));
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.of(card));
        givenSaveReturnsCard();

        srsService.recordQuizAnswer(USER_ID, KANJI_ID, quizAnswer(false, ReviewRating.AGAIN));

        assertThat(card.getRepetitionCount()).isZero();
        assertThat(card.getReviewIntervalDays()).isEqualTo(1);
        assertThat(card.getLapseCount()).isEqualTo(1);
        assertThat(savedLog().getScheduled()).isTrue();
    }

    @Test
    void recordQuizAnswer_shouldCountOnlyOneLapse_forMistakesInARowWhileRelearning() {
        UserKanjiSrs card = card(4, "2.60", 20, LocalDateTime.now().plusDays(10));
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.of(card));
        when(srsRepository.save(any(UserKanjiSrs.class))).thenAnswer(invocation -> invocation.getArgument(0));

        for (int i = 0; i < 6; i++) {
            srsService.recordQuizAnswer(USER_ID, KANJI_ID, quizAnswer(false, ReviewRating.AGAIN));
        }

        assertThat(card.getLapseCount()).isEqualTo(1);
    }

    @Test
    void recordQuizAnswer_shouldLowerTheEasinessOnlyOnce_forMistakesInARowTheSameDay() {
        UserKanjiSrs card = card(2, "2.50", 6, LocalDateTime.now().minusHours(10));
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.of(card));
        when(srsRepository.save(any(UserKanjiSrs.class))).thenAnswer(invocation -> invocation.getArgument(0));

        for (int i = 0; i < 3; i++) {
            srsService.recordQuizAnswer(USER_ID, KANJI_ID, quizAnswer(false, ReviewRating.AGAIN));
        }

        // Lần sai đầu: 2,50 - 0,54. Hai lần sai sau trong cùng ngày học không trừ thêm (trước đây: 1,42 rồi 1,30).
        assertThat(card.getEasinessFactor()).isEqualByComparingTo("1.96");
        assertThat(card.getRepetitionCount()).isZero();
        assertThat(card.getReviewIntervalDays()).isEqualTo(1);
        assertThat(card.getLapseCount()).isEqualTo(1);
    }

    @Test
    void submitReview_shouldLowerTheEasinessAgain_whenTheWordIsForgottenAgainOnAnotherDay() {
        // Quên từ hôm qua (EF đã bị trừ một lần), hôm nay đến hạn và lại quên: ngày học mới thì trừ tiếp.
        UserKanjiSrs card = UserKanjiSrs.builder().userId(USER_ID).kanjiId(KANJI_ID)
                .sm2(new Sm2State(0, new BigDecimal("1.96"))).reviewIntervalDays(1)
                .lastReviewedAt(LocalDateTime.now().minusDays(1)).nextReviewAt(LocalDateTime.now().minusHours(1)).build();
        when(kanjiRepository.existsById(KANJI_ID)).thenReturn(true);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.of(card));
        givenSaveReturnsCard();

        srsService.submitReview(USER_ID, reviewRequest(ReviewRating.AGAIN, 1_000));

        assertThat(card.getEasinessFactor()).isEqualByComparingTo("1.42");
    }

    @Test
    void getStats_shouldNotCountWordsNeverStudied_asDueForReview() {
        // 60 từ trong Ôn tập: 50 từ của bài vừa thêm chưa học, 4 thẻ đến hạn, 1 thẻ đã thuộc, còn lại đang học.
        when(srsRepository.countByUserId(USER_ID)).thenReturn(60L);
        when(srsRepository.countByUserIdAndLastReviewedAtIsNull(USER_ID)).thenReturn(50L);
        when(srsRepository.countByUserIdAndLastReviewedAtIsNotNullAndNextReviewAtLessThanEqual(eq(USER_ID), any()))
                .thenReturn(4L);
        when(srsRepository.countByUserIdAndNextReviewAtAfterAndReviewIntervalDaysGreaterThanEqual(eq(USER_ID), any(),
                eq(SrsService.MASTERED_INTERVAL_DAYS_THRESHOLD))).thenReturn(1L);

        var stats = srsService.getStats(USER_ID);

        assertThat(stats.getTotalCardsStarted()).isEqualTo(60);
        assertThat(stats.getDueForReview()).isEqualTo(4);
        assertThat(stats.getStillLearning()).isEqualTo(5);
        assertThat(stats.getDeeplyMemorized()).isEqualTo(1);
    }

    @Test
    void getStats_shouldCountHardWordsLikeTheHardWordsPage_stubbornAndForgottenOnce() {
        // 5 chỉ cứng đầu, 8 vừa cứng đầu vừa quên 9 lần, 9 chỉ quên 6 lần → 3 từ khó, không đếm 8 hai lần.
        Map<Long, MistakeTracker.Status> stubborn = new LinkedHashMap<>();
        stubborn.put(5L, new MistakeTracker.Status(MistakeTracker.Stage.STUBBORN, DUE.toLocalDate(), 3, 0, 0, false));
        stubborn.put(8L, new MistakeTracker.Status(MistakeTracker.Stage.STUBBORN, DUE.toLocalDate(), 3, 0, 0, false));
        when(learnerHistoryService.stubbornWords(USER_ID)).thenReturn(stubborn);
        when(srsRepository.findByUserIdAndLapseCountGreaterThanEqualOrderByLapseCountDesc(USER_ID, 6))
                .thenReturn(List.of(dueCard(8L, 9), dueCard(9L, 6)));

        assertThat(srsService.getStats(USER_ID).getHardWords()).isEqualTo(3);
    }

    @Test
    void submitReview_shouldNotCountALapse_whenANewCardIsForgotten() {
        UserKanjiSrs neverReviewed = UserKanjiSrs.builder().userId(USER_ID).kanjiId(KANJI_ID)
                .sm2(new Sm2State(0, new BigDecimal("2.50")))
                .reviewIntervalDays(0).nextReviewAt(LocalDateTime.now()).build();
        when(kanjiRepository.existsById(KANJI_ID)).thenReturn(true);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.of(neverReviewed));
        givenSaveReturnsCard();

        srsService.submitReview(USER_ID, reviewRequest(ReviewRating.AGAIN, 1_000));

        assertThat(neverReviewed.getLapseCount()).isZero();
    }

    @Test
    void getDailyCards_shouldFlagHardWords_andMoveThoseBeyondTheFirstFewToTheEnd() {
        srsProperties.setHardWordsUpFront(2);
        List<UserKanjiSrs> due = List.of(dueCard(1L, 6), dueCard(2L, 0), dueCard(3L, 7), dueCard(4L, 9),
                dueCard(5L, 1));
        givenDueCards(due);
        givenPlan(100, 0);
        when(kanjiRepository.findAllById(anyList())).thenReturn(due.stream().map(card -> kanji(card.getKanjiId())).toList());

        List<DailyCardResponse> cards = srsService.getDailyCards(USER_ID, PageRequest.of(0, 20), false).getContent();

        // Cùng mức trễ nên giữ thứ tự; từ khó thứ 3 (id 4) dồn xuống cuối.
        assertThat(cards).extracting(card -> card.getKanji().getId()).containsExactly(1L, 2L, 3L, 5L, 4L);
        assertThat(cards).extracting(DailyCardResponse::isHardWord).containsExactly(true, false, true, false, true);
    }

    @Test
    void getDailyCards_shouldFollowTodaysPlan_andMarkNewWords() {
        UserKanjiSrs newWord = UserKanjiSrs.builder().id(300L).userId(USER_ID).kanjiId(30L)
                .sm2(new Sm2State(0, new BigDecimal("2.50")))
                .reviewIntervalDays(0).nextReviewAt(DUE).lapseCount(0).build();
        List<UserKanjiSrs> due = List.of(dueCard(1L, 0), dueCard(2L, 0), dueCard(3L, 0), newWord);
        givenDueCards(due);
        givenPlan(2, 1);
        when(kanjiRepository.findAllById(anyList())).thenReturn(due.stream().map(card -> kanji(card.getKanjiId())).toList());

        Page<DailyCardResponse> session = srsService.getDailyCards(USER_ID, PageRequest.of(0, 20), false);

        assertThat(session.getTotalElements()).isEqualTo(3);
        assertThat(session.getContent()).extracting(card -> card.getKanji().getId()).containsExactly(1L, 2L, 30L);
        assertThat(session.getContent()).extracting(DailyCardResponse::isNewCard).containsExactly(false, false, true);
    }

    @Test
    void getDailyCards_shouldPreviewTheNextReviewOfEveryRating_withTheLearnersScheduler() {
        UserKanjiSrs newWord = UserKanjiSrs.builder().id(300L).userId(USER_ID).kanjiId(30L)
                .sm2(new Sm2State(0, new BigDecimal("2.50")))
                .reviewIntervalDays(0).nextReviewAt(DUE).lapseCount(0).build();
        List<UserKanjiSrs> due = List.of(dueCard(1L, 0), newWord);
        givenDueCards(due);
        when(kanjiRepository.findAllById(anyList())).thenReturn(due.stream().map(card -> kanji(card.getKanjiId())).toList());

        // SM-2: từ mới chấm gì cũng 1 ngày; từ đã nhớ một lần thì Khó hay Dễ đều 6 ngày.
        assertThat(srsService.getDailyCards(USER_ID, PageRequest.of(0, 20), true).getContent())
                .extracting(card -> card.getKanji().getId(), DailyCardResponse::getIntervals)
                .containsExactlyInAnyOrder(tuple(1L, List.of(1, 6, 6, 6)), tuple(30L, List.of(1, 1, 1, 1)));

        // FSRS: mỗi mức một khoảng ôn - chấm Dễ thì 8 ngày sau mới gặp lại.
        givenScheduling(SchedulerType.FSRS, 0.9);
        assertThat(srsService.getDailyCards(USER_ID, PageRequest.of(0, 20), true).getContent())
                .filteredOn(DailyCardResponse::isNewCard)
                .singleElement()
                .extracting(DailyCardResponse::getIntervals)
                .isEqualTo(List.of(1, 1, 2, 8));
    }

    @Test
    void getDailyCards_shouldPutTheWordsLeastLikelyRemembered_first_withFsrs() {
        LocalDateTime now = LocalDateTime.now();
        // SM-2 coi thẻ 1 trễ hơn (trễ nửa khoảng ôn), nhưng FSRS thấy thẻ 2 yếu hơn nhiều: độ ổn định 3 ngày mà đã
        // 12 ngày chưa ôn (còn nhớ ~78%), còn thẻ 1 ổn định 20 ngày mới qua 3 ngày (~98%).
        UserKanjiSrs strong = UserKanjiSrs.builder().id(101L).userId(USER_ID).kanjiId(1L)
                .sm2(new Sm2State(2, new BigDecimal("2.50")))
                .reviewIntervalDays(2).nextReviewAt(now.minusDays(1))
                .lastReviewedAt(now.minusDays(3)).fsrs(new FsrsState(20.0, 4.0)).lapseCount(0).build();
        UserKanjiSrs weak = UserKanjiSrs.builder().id(102L).userId(USER_ID).kanjiId(2L)
                .sm2(new Sm2State(3, new BigDecimal("2.50")))
                .reviewIntervalDays(10).nextReviewAt(now.minusDays(2))
                .lastReviewedAt(now.minusDays(12)).fsrs(new FsrsState(3.0, 6.0)).lapseCount(0).build();
        List<UserKanjiSrs> due = List.of(strong, weak);
        givenDueCards(due);
        when(kanjiRepository.findAllById(anyList())).thenReturn(due.stream().map(card -> kanji(card.getKanjiId())).toList());

        assertThat(srsService.getDailyCards(USER_ID, PageRequest.of(0, 20), true).getContent())
                .extracting(card -> card.getKanji().getId()).containsExactly(1L, 2L);

        givenScheduling(SchedulerType.FSRS, 0.9);
        assertThat(srsService.getDailyCards(USER_ID, PageRequest.of(0, 20), true).getContent())
                .extracting(card -> card.getKanji().getId()).containsExactly(2L, 1L);
    }

    @Test
    void getDailyCards_shouldTakeEveryDueCard_whenStudyingExtra() {
        List<UserKanjiSrs> due = List.of(dueCard(1L, 0), dueCard(2L, 0), dueCard(3L, 0));
        givenDueCards(due);
        when(kanjiRepository.findAllById(anyList())).thenReturn(due.stream().map(card -> kanji(card.getKanjiId())).toList());

        assertThat(srsService.getDailyCards(USER_ID, PageRequest.of(0, 20), true).getContent()).hasSize(3);
        verify(studyPlanService, never()).today(any());
    }

    @Test
    void getDailyCards_shouldTakeEveryDueCardOfTheChosenLessons_withoutTodaysPlan() {
        List<UserKanjiSrs> due = List.of(dueCard(1L, 0), dueCard(2L, 0));
        when(srsRepository.findDueInLessons(eq(USER_ID), eq(List.of(30L, 31L)), any(), anyInt())).thenReturn(due);
        when(kanjiRepository.findAllById(anyList())).thenReturn(due.stream().map(card -> kanji(card.getKanjiId())).toList());

        assertThat(srsService.getDailyCards(USER_ID, PageRequest.of(0, 20), false, List.of(30L, 31L)).getContent())
                .extracting(card -> card.getKanji().getId()).containsExactlyInAnyOrder(1L, 2L);
        verify(studyPlanService, never()).today(any());
        verify(srsRepository, never()).findByUserIdAndNextReviewAtLessThanEqualOrderByNextReviewAtAsc(any(), any(), any());
    }

    @Test
    void saveNote_shouldTrimTheNote_andClearItWhenBlank() {
        UserKanjiSrs card = card(2, "2.50", 6, LocalDateTime.now().plusDays(2));
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.of(card));

        srsService.saveNote(USER_ID, KANJI_ID, "  KHAI = mở  ");
        assertThat(card.getPersonalNote()).isEqualTo("KHAI = mở");

        srsService.saveNote(USER_ID, KANJI_ID, "   ");
        assertThat(card.getPersonalNote()).isNull();
    }

    @Test
    void saveNote_shouldRefuse_whenTheWordIsNotInTheLearnersReviews() {
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> srsService.saveNote(USER_ID, KANJI_ID, "ghi chú"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getHardWords_shouldListWordsForgottenAtLeastTheThresholdNumberOfTimes() {
        when(srsRepository.findByUserIdAndLapseCountGreaterThanEqualOrderByLapseCountDesc(USER_ID, 6))
                .thenReturn(List.of(dueCard(8L, 9), dueCard(9L, 6)));
        when(kanjiRepository.findAllById(List.of(8L, 9L))).thenReturn(List.of(kanji(9L), kanji(8L)));

        HardWordsResponse response = srsService.getHardWords(USER_ID);

        assertThat(response.getLapseThreshold()).isEqualTo(6);
        assertThat(response.getWords()).extracting(word -> word.getKanji().getId(), HardWordsResponse.Word::getLapseCount)
                .containsExactly(tuple(8L, 9), tuple(9L, 6));
        assertThat(response.getWords()).noneMatch(HardWordsResponse.Word::isStubborn);
    }

    @Test
    void getHardWords_shouldPutStubbornWordsFirst_withWhatTheLearnerConfusesThemWith() {
        // 5 cứng đầu (chưa quên đủ 6 lần), 8 vừa cứng đầu vừa quên 9 lần, 9 chỉ quên 6 lần.
        Map<Long, MistakeTracker.Status> stubborn = new LinkedHashMap<>();
        stubborn.put(5L, new MistakeTracker.Status(MistakeTracker.Stage.STUBBORN, DUE.toLocalDate(), 3, 1, 0, false));
        stubborn.put(8L, new MistakeTracker.Status(MistakeTracker.Stage.STUBBORN, DUE.toLocalDate().minusDays(2), 4, 0,
                0, false));
        when(learnerHistoryService.stubbornWords(USER_ID)).thenReturn(stubborn);
        when(srsRepository.findByUserIdAndLapseCountGreaterThanEqualOrderByLapseCountDesc(USER_ID, 6))
                .thenReturn(List.of(dueCard(8L, 9), dueCard(9L, 6)));
        when(srsRepository.findAllByUserIdAndKanjiIdIn(USER_ID, List.of(5L))).thenReturn(List.of(dueCard(5L, 2)));
        when(kanjiRepository.findAllById(List.of(5L, 8L, 9L))).thenReturn(List.of(kanji(9L), kanji(8L), kanji(5L)));
        when(learnerHistoryService.pastMistakes(USER_ID, List.of(5L, 8L, 9L))).thenReturn(Map.of(5L, Map.of(
                QuizDirection.KANJI_TO_READING, List.of(new LearnerHistoryService.PastMistake("かわく", 2)),
                QuizDirection.READING_TO_KANJI, List.of(new LearnerHistoryService.PastMistake("渇く", 3)))));

        HardWordsResponse response = srsService.getHardWords(USER_ID);

        assertThat(response.getStubbornMissedDays()).isEqualTo(3);
        assertThat(response.getWords()).extracting(word -> word.getKanji().getId(), HardWordsResponse.Word::isStubborn,
                        HardWordsResponse.Word::getMissedDays, HardWordsResponse.Word::getGoodDaysNeeded,
                        HardWordsResponse.Word::getLapseCount, HardWordsResponse.Word::getConfusedWith)
                .containsExactly(
                        tuple(5L, true, 3, 1, 2, "渇く"),
                        tuple(8L, true, 4, 2, 9, null),
                        tuple(9L, false, 0, 0, 6, null));
        assertThat(response.getWords().get(0).getConfusedTimes()).isEqualTo(3);
        assertThat(response.getWords().get(0).getConfusedDirection()).isEqualTo(QuizDirection.READING_TO_KANJI);
        assertThat(srsService.hardWordIds(USER_ID)).containsExactly(5L, 8L, 9L);
    }

    @Test
    void recordQuizAnswer_shouldCountAsReview_whenCorrectAndDue() {
        UserKanjiSrs card = card(2, "2.50", 6, LocalDateTime.now().minusMinutes(1));
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.of(card));
        givenSaveReturnsCard();

        srsService.recordQuizAnswer(USER_ID, KANJI_ID, quizAnswer(true, ReviewRating.EASY));

        // "Dễ" = SM-2 quality 5: EF +0.1, khoảng ôn = round(6 * 2.6).
        assertThat(card.getEasinessFactor()).isEqualByComparingTo("2.60");
        assertThat(card.getReviewIntervalDays()).isEqualTo(16);
        assertThat(savedLog().getScheduled()).isTrue();
    }

    @Test
    void recordQuizAnswer_shouldKeepSchedule_whenCorrectBeforeDue() {
        LocalDateTime due = LocalDateTime.now().plusDays(3);
        UserKanjiSrs card = card(3, "2.50", 15, due);
        when(srsRepository.findByUserIdAndKanjiId(USER_ID, KANJI_ID)).thenReturn(Optional.of(card));

        Optional<LocalDateTime> next = srsService.recordQuizAnswer(USER_ID, KANJI_ID, quizAnswer(true, ReviewRating.EASY));

        assertThat(next).contains(due);
        assertThat(card.getReviewIntervalDays()).isEqualTo(15);
        verify(srsRepository, never()).save(any());
        ReviewLog log = savedLog();
        assertThat(log.getScheduled()).isFalse();
        assertThat(log.getStateBefore()).isEqualTo(CardState.REVIEW);
    }

    private static ReviewRequest reviewRequest(ReviewRating rating, Integer responseMs) {
        ReviewRequest request = new ReviewRequest();
        request.setKanjiId(KANJI_ID);
        request.setRating(rating.value());
        request.setResponseMs(responseMs);
        return request;
    }

    /** Một lần chấm thẻ của từ KANJI_ID; card_existed_before để null như dòng ghi trước V36. */
    private static ReviewLog.ReviewLogBuilder flashcardLog(LocalDateTime reviewedAt) {
        return ReviewLog.builder().userId(USER_ID).kanjiId(KANJI_ID).source(ReviewSource.FLASHCARD).correct(true)
                .rating(ReviewRating.GOOD).stateBefore(CardState.REVIEW).scheduled(true).reviewedAt(reviewedAt);
    }

    private static SrsService.Answer quizAnswer(boolean correct, ReviewRating rating) {
        return new SrsService.Answer(ReviewSource.QUIZ, QuizDirection.KANJI_TO_READING, correct, rating, 3_000, "あく");
    }

    /** Thẻ đã ôn ít nhất một lần, lần ôn trước cách {@code nextReviewAt} đúng một khoảng ôn. */
    private static UserKanjiSrs card(int repetitions, String ef, int intervalDays, LocalDateTime nextReviewAt) {
        return UserKanjiSrs.builder()
                .userId(USER_ID)
                .kanjiId(KANJI_ID)
                .sm2(new Sm2State(repetitions, new BigDecimal(ef)))
                
                .reviewIntervalDays(intervalDays)
                .nextReviewAt(nextReviewAt)
                .lastReviewedAt(nextReviewAt.minusDays(intervalDays))
                .build();
    }

    private static final LocalDateTime DUE = LocalDateTime.now().minusHours(3);

    /** Thẻ đã học, đến hạn cùng lúc với các thẻ khác (cùng mức trễ). */
    private static UserKanjiSrs dueCard(long kanjiId, int lapses) {
        LocalDateTime due = DUE;
        return UserKanjiSrs.builder().id(kanjiId + 100).userId(USER_ID).kanjiId(kanjiId)
                .sm2(new Sm2State(1, new BigDecimal("2.30")))
                .reviewIntervalDays(1).nextReviewAt(due)
                .lastReviewedAt(due.minusDays(1)).lapseCount(lapses).build();
    }

    private static Kanji kanji(long id) {
        return Kanji.builder().id(id).character("語" + id).hanViet("NGỮ").meaning("nghĩa " + id).build();
    }

    private void givenDueCards(List<UserKanjiSrs> due) {
        when(srsRepository.findByUserIdAndNextReviewAtLessThanEqualOrderByNextReviewAtAsc(eq(USER_ID), any(), any()))
                .thenReturn(new PageImpl<>(due));
    }

    private void givenPlan(int reviewsToday, int newToday) {
        when(studyPlanService.today(USER_ID))
                .thenReturn(DailyPlanResponse.builder().reviewsToday(reviewsToday).newToday(newToday).build());
    }

    private void givenScheduling(SchedulerType scheduler, double desiredRetention) {
        givenScheduling(scheduler, desiredRetention, Fsrs.withDefaults());
    }

    private void givenScheduling(SchedulerType scheduler, double desiredRetention, Fsrs fsrs) {
        when(learningProfileService.scheduling(USER_ID))
                .thenReturn(new SchedulingSettings(scheduler, desiredRetention, fsrs));
    }

    private void givenSaveReturnsCard() {
        when(srsRepository.save(any(UserKanjiSrs.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private UserKanjiSrs savedCard() {
        ArgumentCaptor<UserKanjiSrs> captor = ArgumentCaptor.forClass(UserKanjiSrs.class);
        verify(srsRepository).save(captor.capture());
        return captor.getValue();
    }

    private ReviewLog savedLog() {
        ArgumentCaptor<ReviewLog> captor = ArgumentCaptor.forClass(ReviewLog.class);
        verify(reviewLogRepository).save(captor.capture());
        return captor.getValue();
    }
}
