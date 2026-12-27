package com.kanjimastery.backend.service;

import com.kanjimastery.backend.model.QuizDirection;
import com.kanjimastery.backend.model.UserKanjiSrs;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Lịch sử học của một người với một nhóm từ (cả bài hoặc cả cấp độ đang làm trắc nghiệm), đọc một lần bằng
 * {@link LearnerHistoryService}.
 *
 * @param cards      thẻ ôn tập theo kanjiId (chỉ những từ đã có trong lịch ôn)
 * @param words      lượt trả lời theo kanjiId (chỉ những từ đã từng trả lời)
 * @param directions lượt trả lời trắc nghiệm của người học theo từng hướng hỏi, trên mọi từ, trong 30 ngày gần đây
 * @param statuses   vòng sửa từ sai theo kanjiId (chỉ những từ có trả lời trong {@link MistakeTracker#HISTORY_DAYS}
 *                   ngày gần đây)
 */
public record LearnerHistory(LocalDateTime now,
                             Map<Long, UserKanjiSrs> cards,
                             Map<Long, WordHistory> words,
                             Map<QuizDirection, Tally> directions,
                             Map<Long, MistakeTracker.Status> statuses) {

    /** Số lần trả lời và số lần sai. */
    public record Tally(long answers, long errors) {
        public static final Tally NONE = new Tally(0, 0);
    }

    /**
     * @param byDirection    lượt trả lời trắc nghiệm theo từng hướng hỏi
     * @param lastAnsweredAt lần trả lời gần nhất (mọi nơi: lật thẻ, trắc nghiệm, bài thi)
     */
    public record WordHistory(Map<QuizDirection, Tally> byDirection, LocalDateTime lastAnsweredAt) {
    }

    public static LearnerHistory empty(LocalDateTime now) {
        return new LearnerHistory(now, Map.of(), Map.of(), Map.of(), Map.of());
    }

    /** Thẻ ôn tập của từ, null nếu từ chưa có trong lịch ôn. */
    public UserKanjiSrs card(Long kanjiId) {
        return cards.get(kanjiId);
    }

    /** Chưa từng trả lời lần nào - kể cả từ đã thêm vào Ôn tập mà chưa ôn. */
    public boolean isNew(Long kanjiId) {
        UserKanjiSrs card = cards.get(kanjiId);
        return !words.containsKey(kanjiId) && (card == null || card.getLastReviewedAt() == null);
    }

    /** Lần gặp gần nhất: theo lịch sử trả lời, không có thì theo lần ôn của thẻ; null nếu chưa từng. */
    public LocalDateTime lastAnsweredAt(Long kanjiId) {
        WordHistory word = words.get(kanjiId);
        if (word != null && word.lastAnsweredAt() != null) {
            return word.lastAnsweredAt();
        }
        UserKanjiSrs card = cards.get(kanjiId);
        return card == null ? null : card.getLastReviewedAt();
    }

    public MistakeTracker.Status status(Long kanjiId) {
        return statuses.getOrDefault(kanjiId, MistakeTracker.Status.NONE);
    }

    public Tally tally(Long kanjiId, QuizDirection direction) {
        WordHistory word = words.get(kanjiId);
        return word == null ? Tally.NONE : word.byDirection().getOrDefault(direction, Tally.NONE);
    }

    public Tally directionTally(QuizDirection direction) {
        return directions.getOrDefault(direction, Tally.NONE);
    }
}
