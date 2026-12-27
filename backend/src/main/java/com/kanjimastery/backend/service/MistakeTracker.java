package com.kanjimastery.backend.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Vòng sửa từ sai. Trạng thái của một từ được tính lại từ các lần trả lời (trắc nghiệm, lật thẻ) mỗi khi cần, không lưu
 * riêng - nên hoàn tác chấm thẻ vẫn ra đúng. Mỗi ngày học có trả lời từ đó là một "ngày sai" (sai ít nhất một lần) hoặc
 * một "ngày nhớ" (không sai lần nào).
 * <ul>
 *   <li>Sai lần đầu: từ thành <b>đang sửa</b> trong tối đa {@value #FIXING_DAYS} ngày kể từ ngày sai đó. Có đủ
 *       {@value #GOOD_DAYS_TO_FIX} ngày nhớ là xong. Hết hạn mà chưa đủ (thường vì ít luyện chứ không phải vì khó) cũng
 *       về bình thường - lịch ôn SM-2/FSRS vẫn nhắc từ đó như cũ.</li>
 *   <li>Đang sửa mà sai ở {@value #MISSED_DAYS_TO_STICK} ngày khác nhau: thành <b>cứng đầu</b> - tạm không vào trắc
 *       nghiệm tự chọn từ, luyện riêng ở trang Từ khó; có {@value #GOOD_DAYS_TO_UNSTICK} ngày nhớ thì về bình thường.</li>
 *   <li>Trong một ngày, từ đang sửa <b>xong hôm nay</b> khi lần trả lời đầu tiên hôm đó đúng, khi đã đúng
 *       {@value #CORRECT_IN_A_ROW} lần liền sau lần sai, hoặc đã trả lời đủ {@value #MAX_DAILY_ANSWERS} lần.</li>
 * </ul>
 * Chỉ xét lịch sử {@value #HISTORY_DAYS} ngày gần nhất, nên từ cứng đầu bỏ không luyện quá ngần ấy ngày tự về bình thường.
 */
final class MistakeTracker {

    static final int FIXING_DAYS = 7;
    static final int GOOD_DAYS_TO_FIX = 3;
    static final int MISSED_DAYS_TO_STICK = 3;
    static final int GOOD_DAYS_TO_UNSTICK = 2;
    static final int CORRECT_IN_A_ROW = 2;
    static final int MAX_DAILY_ANSWERS = 5;
    static final int HISTORY_DAYS = 60;

    enum Stage {
        NORMAL,
        FIXING,
        STUBBORN
    }

    /** Một lần trả lời: thuộc ngày học nào, đúng hay sai. */
    record Answer(LocalDate day, boolean correct) {
    }

    /**
     * @param since        ngày bắt đầu trạng thái hiện tại (ngày sai đầu của đợt sửa, ngày thành cứng đầu); null nếu
     *                     bình thường
     * @param missedDays   số ngày sai kể từ đầu đợt sửa
     * @param goodDays     số ngày nhớ của trạng thái hiện tại
     * @param answersToday số lần trả lời hôm nay
     * @param doneToday    hôm nay đã trả lời và không cần hỏi thêm - chỉ có nghĩa với từ đang sửa
     */
    record Status(Stage stage, LocalDate since, int missedDays, int goodDays, int answersToday, boolean doneToday) {

        static final Status NONE = new Status(Stage.NORMAL, null, 0, 0, 0, false);

        /** Còn thiếu bấy nhiêu ngày nhớ để ra khỏi trạng thái hiện tại; 0 nếu bình thường. */
        int goodDaysNeeded() {
            return switch (stage) {
                case NORMAL -> 0;
                case FIXING -> GOOD_DAYS_TO_FIX - goodDays;
                case STUBBORN -> GOOD_DAYS_TO_UNSTICK - goodDays;
            };
        }
    }

    /** Các lần trả lời một từ trong một ngày học; {@code correctAtEnd} = số lần đúng liền nhau ở cuối ngày. */
    private record Day(LocalDate date, int answers, boolean missed, int correctAtEnd) {
    }

    private MistakeTracker() {
    }

    /** @param answers các lần trả lời một từ theo thứ tự thời gian, đã lọc trong {@link #HISTORY_DAYS} ngày gần nhất */
    static Status status(List<Answer> answers, LocalDate today) {
        List<Day> days = days(answers);
        Stage stage = Stage.NORMAL;
        LocalDate since = null;
        int missedDays = 0;
        int goodDays = 0;
        for (Day day : days) {
            if (stage == Stage.FIXING && expired(since, day.date())) {
                stage = Stage.NORMAL;
            }
            if (stage == Stage.NORMAL) {
                if (day.missed()) {
                    stage = Stage.FIXING;
                    since = day.date();
                    missedDays = 1;
                    goodDays = 0;
                }
            } else if (day.missed()) {
                missedDays++;
                if (stage == Stage.FIXING && missedDays >= MISSED_DAYS_TO_STICK) {
                    stage = Stage.STUBBORN;
                    since = day.date();
                    goodDays = 0;
                }
            } else if (++goodDays >= (stage == Stage.FIXING ? GOOD_DAYS_TO_FIX : GOOD_DAYS_TO_UNSTICK)) {
                stage = Stage.NORMAL;
            }
        }
        // Hết hạn sửa trong những ngày không đụng tới từ đó.
        if (stage == Stage.FIXING && expired(since, today)) {
            stage = Stage.NORMAL;
        }
        if (stage == Stage.NORMAL) {
            since = null;
            missedDays = 0;
            goodDays = 0;
        }

        Day todays = days.isEmpty() || !days.get(days.size() - 1).date().equals(today) ? null : days.get(days.size() - 1);
        int answersToday = todays == null ? 0 : todays.answers();
        boolean doneToday = todays != null && (answersToday >= MAX_DAILY_ANSWERS || !todays.missed()
                || todays.correctAtEnd() >= CORRECT_IN_A_ROW);
        return new Status(stage, since, missedDays, goodDays, answersToday, doneToday);
    }

    /** Đợt sửa bắt đầu {@code since} đã hết hạn vào ngày {@code day} chưa. */
    private static boolean expired(LocalDate since, LocalDate day) {
        return !day.isBefore(since.plusDays(FIXING_DAYS));
    }

    private static List<Day> days(List<Answer> answers) {
        List<Day> days = new ArrayList<>();
        LocalDate date = null;
        int count = 0;
        boolean missed = false;
        int correctAtEnd = 0;
        for (Answer answer : answers) {
            if (!answer.day().equals(date)) {
                if (date != null) {
                    days.add(new Day(date, count, missed, correctAtEnd));
                }
                date = answer.day();
                count = 0;
                missed = false;
                correctAtEnd = 0;
            }
            count++;
            missed |= !answer.correct();
            correctAtEnd = answer.correct() ? correctAtEnd + 1 : 0;
        }
        if (date != null) {
            days.add(new Day(date, count, missed, correctAtEnd));
        }
        return days;
    }
}
