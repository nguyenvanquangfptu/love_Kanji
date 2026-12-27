package com.kanjimastery.backend.service;

import com.kanjimastery.backend.model.Kanji;
import com.kanjimastery.backend.model.QuizWordGroup;
import com.kanjimastery.backend.model.Sm2State;
import com.kanjimastery.backend.model.UserKanjiSrs;
import com.kanjimastery.backend.service.AdaptiveQuizPlanner.Mix;
import com.kanjimastery.backend.service.AdaptiveQuizPlanner.Pick;
import com.kanjimastery.backend.service.LearnerHistory.Tally;
import com.kanjimastery.backend.service.LearnerHistory.WordHistory;
import com.kanjimastery.backend.service.MistakeTracker.Stage;
import com.kanjimastery.backend.service.MistakeTracker.Status;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static com.kanjimastery.backend.model.QuizDirection.KANJI_TO_READING;
import static com.kanjimastery.backend.model.QuizDirection.READING_TO_KANJI;
import static org.assertj.core.api.Assertions.assertThat;

class AdaptiveQuizPlannerTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 2, 9, 0);
    private static final LocalDate TODAY = NOW.toLocalDate();

    /** Đang sửa từ hôm qua, hôm nay chưa hỏi. */
    private static final Status FIXING = new Status(Stage.FIXING, TODAY.minusDays(1), 1, 0, 0, false);
    /** Đang sửa, hôm nay đã đúng ngay lần đầu. */
    private static final Status FIXING_DONE = new Status(Stage.FIXING, TODAY.minusDays(1), 1, 1, 1, true);
    private static final Status STUBBORN = new Status(Stage.STUBBORN, TODAY.minusDays(1), 3, 0, 0, false);

    @Test
    void group_shouldTellFixingNewAndReviewWords() {
        Map<Long, UserKanjiSrs> cards = Map.of(
                3L, card(3L, NOW, null),                                   // vừa thêm vào Ôn tập, chưa ôn
                5L, card(5L, NOW.plusDays(2), NOW.minusDays(4)));          // đã ôn (từ trước khi có lịch sử trả lời)
        Map<Long, WordHistory> words = Map.of(
                1L, answered(NOW.minusDays(1)),
                4L, answered(NOW.minusDays(9)));
        LearnerHistory history = history(cards, words, Map.of(1L, FIXING));

        assertThat(LongStream.rangeClosed(1, 5).mapToObj(id -> AdaptiveQuizPlanner.group(word(id), history)))
                .containsExactly(QuizWordGroup.FIXING, QuizWordGroup.NEW, QuizWordGroup.NEW, QuizWordGroup.REVIEW,
                        QuizWordGroup.REVIEW);
    }

    @Test
    void resting_shouldRestStubbornWords_andFixingWordsDoneForToday() {
        LearnerHistory history = history(Map.of(), Map.of(), Map.of(1L, STUBBORN, 2L, FIXING_DONE, 3L, FIXING));

        assertThat(LongStream.rangeClosed(1, 4).mapToObj(id -> AdaptiveQuizPlanner.resting(word(id), history)))
                .containsExactly(true, true, false, false);
    }

    @Test
    void selectWords_shouldSplitTwentyQuestionsByMode() {
        // 1-20 đang sửa, 21-50 chưa gặp, 51-70 đã gặp.
        Map<Long, Status> statuses = new HashMap<>();
        Map<Long, WordHistory> words = new HashMap<>();
        for (long id = 1; id <= 20; id++) {
            statuses.put(id, FIXING);
            words.put(id, answered(NOW.minusDays(1)));
        }
        for (long id = 51; id <= 70; id++) {
            words.put(id, answered(NOW.minusDays(5)));
        }
        LearnerHistory history = history(Map.of(), words, statuses);
        List<Kanji> pool = words(1, 70);

        assertThat(countByGroup(AdaptiveQuizPlanner.selectWords(pool, 20, history, Mix.BALANCED, new Random(1))))
                .containsExactlyInAnyOrderEntriesOf(Map.of(QuizWordGroup.FIXING, 6L, QuizWordGroup.NEW, 10L,
                        QuizWordGroup.REVIEW, 4L));
        assertThat(countByGroup(AdaptiveQuizPlanner.selectWords(pool, 20, history, Mix.NEW_WORDS, new Random(2))))
                .containsExactlyInAnyOrderEntriesOf(Map.of(QuizWordGroup.FIXING, 3L, QuizWordGroup.NEW, 14L,
                        QuizWordGroup.REVIEW, 3L));
        List<Pick> fixMistakes = AdaptiveQuizPlanner.selectWords(pool, 20, history, Mix.FIX_MISTAKES, new Random(3));
        assertThat(countByGroup(fixMistakes))
                .containsExactlyInAnyOrderEntriesOf(Map.of(QuizWordGroup.FIXING, 14L, QuizWordGroup.NEW, 3L,
                        QuizWordGroup.REVIEW, 3L));
        assertThat(fixMistakes).extracting(pick -> pick.kanji().getId()).doesNotHaveDuplicates();
        assertThat(fixMistakes).allSatisfy(pick -> assertThat(pick.group())
                .isEqualTo(AdaptiveQuizPlanner.group(pick.kanji(), history)));
    }

    @Test
    void selectWords_shouldSplitTenQuestionsInTheSameShares() {
        Map<Long, Status> statuses = new HashMap<>();
        Map<Long, WordHistory> words = new HashMap<>();
        for (long id = 1; id <= 10; id++) {
            statuses.put(id, FIXING);
            words.put(id, answered(NOW.minusDays(1)));
        }
        for (long id = 21; id <= 30; id++) {
            words.put(id, answered(NOW.minusDays(5)));
        }
        LearnerHistory history = history(Map.of(), words, statuses);

        assertThat(countByGroup(AdaptiveQuizPlanner.selectWords(words(1, 30), 10, history, Mix.BALANCED, new Random(4))))
                .containsExactlyInAnyOrderEntriesOf(Map.of(QuizWordGroup.FIXING, 3L, QuizWordGroup.NEW, 5L,
                        QuizWordGroup.REVIEW, 2L));
    }

    @Test
    void selectWords_shouldFillAShortGroupFromTheOthers_inTheOrderOfTheMode() {
        // 1-2 đang sửa, 3-32 chưa gặp, 33-62 đã gặp.
        Map<Long, Status> statuses = new HashMap<>();
        Map<Long, WordHistory> words = new HashMap<>();
        for (long id = 1; id <= 2; id++) {
            statuses.put(id, FIXING);
            words.put(id, answered(NOW.minusDays(1)));
        }
        for (long id = 33; id <= 62; id++) {
            words.put(id, answered(NOW.minusDays(5)));
        }
        LearnerHistory history = history(Map.of(), words, statuses);
        List<Kanji> pool = words(1, 62);

        // Cân bằng thiếu 4 từ đang sửa: bù bằng từ mới trước.
        assertThat(countByGroup(AdaptiveQuizPlanner.selectWords(pool, 20, history, Mix.BALANCED, new Random(5))))
                .containsExactlyInAnyOrderEntriesOf(Map.of(QuizWordGroup.FIXING, 2L, QuizWordGroup.NEW, 14L,
                        QuizWordGroup.REVIEW, 4L));
        // Sửa từ sai thiếu 12 từ đang sửa: bù bằng từ ôn lại trước.
        assertThat(countByGroup(AdaptiveQuizPlanner.selectWords(pool, 20, history, Mix.FIX_MISTAKES, new Random(6))))
                .containsExactlyInAnyOrderEntriesOf(Map.of(QuizWordGroup.FIXING, 2L, QuizWordGroup.NEW, 3L,
                        QuizWordGroup.REVIEW, 15L));
    }

    @Test
    void selectWords_shouldNeverPickRestingWords_evenWhenTheQuizEndsUpShorter() {
        LearnerHistory history = history(Map.of(), Map.of(), Map.of(1L, STUBBORN, 2L, STUBBORN, 3L, FIXING_DONE));

        assertThat(AdaptiveQuizPlanner.selectWords(words(1, 4), 10, history, Mix.FIX_MISTAKES, new Random(7)))
                .extracting(pick -> pick.kanji().getId())
                .containsExactly(4L);
        assertThat(AdaptiveQuizPlanner.selectWords(words(1, 3), 10, history, Mix.BALANCED, new Random(7))).isEmpty();
    }

    @Test
    void selectWords_shouldTakeNewWordsInPoolOrder() {
        List<Kanji> pool = new ArrayList<>(words(1, 30));
        Collections.reverse(pool); // thứ tự bài khác thứ tự id

        assertThat(AdaptiveQuizPlanner.selectWords(pool, 10, LearnerHistory.empty(NOW), Mix.NEW_WORDS, new Random(8)))
                .extracting(pick -> pick.kanji().getId())
                .containsExactlyInAnyOrderElementsOf(LongStream.rangeClosed(21, 30).boxed().toList());
    }

    @Test
    void selectWords_shouldAskFixingWordsNotAskedTodayFirst_thenTheLongestUnseen() {
        Map<Long, Status> statuses = Map.of(
                1L, new Status(Stage.FIXING, TODAY, 1, 0, 2, false),  // hôm nay đã hỏi, chưa xong
                2L, FIXING,
                3L, FIXING);
        Map<Long, WordHistory> words = new HashMap<>(Map.of(
                1L, answered(NOW.minusHours(1)),
                2L, answered(NOW.minusDays(3)),
                3L, answered(NOW.minusDays(1))));
        for (long id = 11; id <= 20; id++) {
            words.put(id, answered(NOW.minusDays(5)));
        }
        LearnerHistory history = history(Map.of(), words, statuses);
        List<Kanji> pool = new ArrayList<>(words(1, 3));
        pool.addAll(words(11, 20));

        // 7 câu cân bằng: 2 suất đang sửa, phần còn lại bù bằng từ ôn lại.
        List<Pick> picks = AdaptiveQuizPlanner.selectWords(pool, 7, history, Mix.BALANCED, new Random(9));

        assertThat(picks).filteredOn(pick -> pick.group() == QuizWordGroup.FIXING)
                .extracting(pick -> pick.kanji().getId())
                .containsExactlyInAnyOrder(2L, 3L);
    }

    @Test
    void selectWords_shouldReviewDueCardsFirst_thenTheLongestUnseen() {
        Map<Long, UserKanjiSrs> cards = Map.of(
                1L, card(1L, NOW.minusDays(5), NOW.minusDays(11)),     // quá hạn 5 ngày
                2L, card(2L, NOW.minusDays(1), NOW.minusDays(7)),      // quá hạn 1 ngày
                3L, card(3L, NOW.plusDays(9), NOW.minusDays(10)),
                4L, card(4L, NOW.plusDays(9), NOW.minusDays(1)),       // vừa gặp hôm qua
                5L, card(5L, NOW.plusDays(9), NOW.minusDays(5)));
        LearnerHistory history = history(cards, Map.of(), Map.of());

        // 20 câu cân bằng, chưa có từ đang sửa: 4 suất ôn lại, phần còn lại là từ mới (6-40).
        List<Pick> picks = AdaptiveQuizPlanner.selectWords(words(1, 40), 20, history, Mix.BALANCED, new Random(10));

        assertThat(picks).filteredOn(pick -> pick.group() == QuizWordGroup.REVIEW)
                .extracting(pick -> pick.kanji().getId())
                .containsExactlyInAnyOrder(1L, 2L, 3L, 5L);
    }

    @Test
    void selectWords_shouldTreatEveryWordAsNew_withoutAnyHistory() {
        List<Pick> picks = AdaptiveQuizPlanner.selectWords(words(1, 4), 10, LearnerHistory.empty(NOW), Mix.BALANCED,
                new Random(11));

        assertThat(picks).extracting(pick -> pick.kanji().getId()).containsExactlyInAnyOrder(1L, 2L, 3L, 4L);
        assertThat(picks).allSatisfy(pick -> assertThat(pick.group()).isEqualTo(QuizWordGroup.NEW));
    }

    @Test
    void selectForPractice_shouldKeepStubbornWords_andAskWordsNotAskedTodayFirst() {
        Map<Long, Status> statuses = Map.of(
                1L, STUBBORN,
                2L, new Status(Stage.STUBBORN, TODAY.minusDays(1), 3, 0, 1, true));  // hôm nay đã luyện
        Map<Long, WordHistory> words = Map.of(
                1L, answered(NOW.minusDays(2)),
                2L, answered(NOW.minusHours(1)),
                3L, answered(NOW.minusDays(20)));
        LearnerHistory history = history(Map.of(), words, statuses);

        assertThat(AdaptiveQuizPlanner.selectForPractice(words(1, 3), 2, history, new Random(12)))
                .extracting(Kanji::getId)
                .containsExactlyInAnyOrder(1L, 3L);
    }

    @Test
    void chooseDirection_shouldBeEven_withoutAnyHistory() {
        assertThat(readingQuestionsOutOf2000(word(1L), LearnerHistory.empty(NOW))).isBetween(900L, 1100L);
    }

    @Test
    void chooseDirection_shouldLeanTowardsTheDirectionTheLearnerGetsWrongForThatWord() {
        // Hỏi cách đọc 4 lần đúng cả 4, hỏi cách viết 3 lần sai 2: nên hỏi cách viết ~72% số lần.
        LearnerHistory history = history(Map.of(), Map.of(1L, new WordHistory(Map.of(
                KANJI_TO_READING, new Tally(4, 0),
                READING_TO_KANJI, new Tally(3, 2)), NOW.minusDays(1))), Map.of());

        assertThat(readingQuestionsOutOf2000(word(1L), history)).isBetween(450L, 650L);
    }

    @Test
    void chooseDirection_shouldFollowTheLearnersOverallWeakness_forAnUnseenWord() {
        // Người học hay sai khi chọn cách viết (10/20) nhưng hầu như không sai cách đọc (0/20): ~80% hỏi cách viết.
        LearnerHistory history = new LearnerHistory(NOW, Map.of(), Map.of(), Map.of(
                KANJI_TO_READING, new Tally(20, 0),
                READING_TO_KANJI, new Tally(20, 10)), Map.of());

        assertThat(readingQuestionsOutOf2000(word(1L), history)).isBetween(280L, 500L);
    }

    private static long readingQuestionsOutOf2000(Kanji kanji, LearnerHistory history) {
        Random random = new Random(11);
        return LongStream.range(0, 2000)
                .filter(i -> AdaptiveQuizPlanner.chooseDirection(kanji, history, random).equals(KANJI_TO_READING))
                .count();
    }

    private static Map<QuizWordGroup, Long> countByGroup(List<Pick> picks) {
        return picks.stream().collect(Collectors.groupingBy(Pick::group, Collectors.counting()));
    }

    private static LearnerHistory history(Map<Long, UserKanjiSrs> cards, Map<Long, WordHistory> words,
                                          Map<Long, Status> statuses) {
        return new LearnerHistory(NOW, cards, words, Map.of(), statuses);
    }

    private static WordHistory answered(LocalDateTime lastAnsweredAt) {
        return new WordHistory(Map.of(KANJI_TO_READING, new Tally(1, 0)), lastAnsweredAt);
    }

    private static List<Kanji> words(long fromId, long toId) {
        return LongStream.rangeClosed(fromId, toId).mapToObj(AdaptiveQuizPlannerTest::word).toList();
    }

    private static Kanji word(long id) {
        return Kanji.builder().id(id).character("語" + id).reading("ご" + id).meaning("nghĩa " + id).build();
    }

    private static UserKanjiSrs card(long kanjiId, LocalDateTime nextReviewAt, LocalDateTime lastReviewedAt) {
        return UserKanjiSrs.builder()
                .kanjiId(kanjiId)
                .sm2(new Sm2State(3, new BigDecimal("2.50")))
                .reviewIntervalDays(6)
                .nextReviewAt(nextReviewAt)
                .lastReviewedAt(lastReviewedAt)
                .build();
    }
}
