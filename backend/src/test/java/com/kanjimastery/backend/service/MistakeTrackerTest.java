package com.kanjimastery.backend.service;

import com.kanjimastery.backend.service.MistakeTracker.Answer;
import com.kanjimastery.backend.service.MistakeTracker.Stage;
import com.kanjimastery.backend.service.MistakeTracker.Status;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MistakeTrackerTest {

    private static final LocalDate DAY_0 = LocalDate.of(2026, 12, 1);

    @Test
    void status_shouldStayNormal_whileTheWordIsNeverMissed() {
        Status status = MistakeTracker.status(answers(right(0), right(2), right(5), right(5)), day(5));

        assertThat(status.stage()).isEqualTo(Stage.NORMAL);
        assertThat(status.since()).isNull();
        assertThat(status.answersToday()).isEqualTo(2);
    }

    @Test
    void status_shouldStartFixing_onTheFirstMissedDay() {
        Status status = MistakeTracker.status(answers(right(0), wrong(1), right(1)), day(1));

        assertThat(status.stage()).isEqualTo(Stage.FIXING);
        assertThat(status.since()).isEqualTo(day(1));
        assertThat(status.missedDays()).isEqualTo(1);
        assertThat(status.goodDays()).isZero();
        assertThat(status.goodDaysNeeded()).isEqualTo(3);
    }

    @Test
    void status_shouldBeFixed_afterThreeGoodDays_evenWithADayMissedBetween() {
        List<Answer> twoGoodDays = answers(wrong(0), right(1), wrong(2), right(3));
        List<Answer> threeGoodDays = answers(wrong(0), right(1), wrong(2), right(3), right(4));

        assertThat(MistakeTracker.status(twoGoodDays, day(3)))
                .extracting(Status::stage, Status::missedDays, Status::goodDays)
                .containsExactly(Stage.FIXING, 2, 2);
        assertThat(MistakeTracker.status(threeGoodDays, day(4)).stage()).isEqualTo(Stage.NORMAL);
    }

    @Test
    void status_shouldCountADayAsMissed_whenAnyAnswerThatDayIsWrong() {
        // Hôm đầu đúng rồi mới sai: vẫn là ngày sai.
        Status status = MistakeTracker.status(answers(right(0), wrong(0), right(0)), day(0));

        assertThat(status.stage()).isEqualTo(Stage.FIXING);
    }

    @Test
    void status_shouldTurnStubborn_whenMissedOnThreeDaysOfTheRound() {
        Status status = MistakeTracker.status(answers(wrong(0), right(1), wrong(2), wrong(4)), day(4));

        assertThat(status.stage()).isEqualTo(Stage.STUBBORN);
        assertThat(status.since()).isEqualTo(day(4));
        assertThat(status.missedDays()).isEqualTo(3);
        assertThat(status.goodDays()).isZero();
        assertThat(status.goodDaysNeeded()).isEqualTo(2);
    }

    @Test
    void status_shouldGoBackToNormal_whenTheRoundEndsWithoutEnoughGoodDays() {
        List<Answer> answers = answers(wrong(0), right(1));

        assertThat(MistakeTracker.status(answers, day(6)).stage()).isEqualTo(Stage.FIXING);
        assertThat(MistakeTracker.status(answers, day(7)).stage()).isEqualTo(Stage.NORMAL);
    }

    @Test
    void status_shouldStartANewRound_whenMissedAgainAfterTheRoundEnded() {
        // Sai ngày 0 và 3 (2 ngày), hết hạn ngày 7; sai lại ngày 8 là đợt mới - không thành cứng đầu.
        Status status = MistakeTracker.status(answers(wrong(0), wrong(3), wrong(8)), day(8));

        assertThat(status).extracting(Status::stage, Status::since, Status::missedDays)
                .containsExactly(Stage.FIXING, day(8), 1);
    }

    @Test
    void status_shouldLetAStubbornWordGo_afterTwoGoodDays_evenWithAMissedDayBetween() {
        List<Answer> oneGoodDay = answers(wrong(0), wrong(1), wrong(2), right(3), wrong(4));
        List<Answer> twoGoodDays = answers(wrong(0), wrong(1), wrong(2), right(3), wrong(4), right(5));

        assertThat(MistakeTracker.status(oneGoodDay, day(4)))
                .extracting(Status::stage, Status::missedDays, Status::goodDays)
                .containsExactly(Stage.STUBBORN, 4, 1);
        assertThat(MistakeTracker.status(twoGoodDays, day(5)).stage()).isEqualTo(Stage.NORMAL);
    }

    @Test
    void status_shouldStayStubborn_whileTheWordIsNotPractised() {
        Status status = MistakeTracker.status(answers(wrong(0), wrong(1), wrong(2)), day(40));

        assertThat(status.stage()).isEqualTo(Stage.STUBBORN);
        assertThat(status.answersToday()).isZero();
        assertThat(status.doneToday()).isFalse();
    }

    @Test
    void status_shouldBeDoneToday_whenTheFirstAnswerTodayIsRight() {
        Status status = MistakeTracker.status(answers(wrong(0), right(1)), day(1));

        assertThat(status).extracting(Status::stage, Status::goodDays, Status::answersToday, Status::doneToday)
                .containsExactly(Stage.FIXING, 1, 1, true);
    }

    @Test
    void status_shouldNotBeDoneToday_untilRightTwiceInARowAfterTheMistake() {
        assertThat(MistakeTracker.status(answers(wrong(0)), day(0)).doneToday()).isFalse();
        assertThat(MistakeTracker.status(answers(wrong(0), right(0)), day(0)).doneToday()).isFalse();
        assertThat(MistakeTracker.status(answers(wrong(0), right(0), wrong(0), right(0)), day(0)).doneToday()).isFalse();
        assertThat(MistakeTracker.status(answers(wrong(0), right(0), right(0)), day(0)).doneToday()).isTrue();
    }

    @Test
    void status_shouldBeDoneToday_afterFiveAnswers_evenIfStillWrong() {
        List<Answer> fourWrong = answers(wrong(0), wrong(0), wrong(0), wrong(0));
        List<Answer> fiveWrong = answers(wrong(0), wrong(0), wrong(0), wrong(0), wrong(0));

        assertThat(MistakeTracker.status(fourWrong, day(0)).doneToday()).isFalse();
        assertThat(MistakeTracker.status(fiveWrong, day(0)))
                .extracting(Status::answersToday, Status::doneToday)
                .containsExactly(5, true);
    }

    @Test
    void status_shouldNotBeDoneToday_whenNotAnsweredToday() {
        Status status = MistakeTracker.status(answers(wrong(0)), day(1));

        assertThat(status).extracting(Status::stage, Status::answersToday, Status::doneToday)
                .containsExactly(Stage.FIXING, 0, false);
    }

    @Test
    void status_shouldBeNone_withoutAnswers() {
        assertThat(MistakeTracker.status(List.of(), day(0))).isEqualTo(Status.NONE);
    }

    private static LocalDate day(int offset) {
        return DAY_0.plusDays(offset);
    }

    private static Answer right(int dayOffset) {
        return new Answer(day(dayOffset), true);
    }

    private static Answer wrong(int dayOffset) {
        return new Answer(day(dayOffset), false);
    }

    private static List<Answer> answers(Answer... answers) {
        return new ArrayList<>(List.of(answers));
    }
}
