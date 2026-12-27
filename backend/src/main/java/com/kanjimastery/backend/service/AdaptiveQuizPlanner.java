package com.kanjimastery.backend.service;

import com.kanjimastery.backend.model.QuizDirection;
import com.kanjimastery.backend.model.Kanji;
import com.kanjimastery.backend.model.QuizWordGroup;
import com.kanjimastery.backend.model.UserKanjiSrs;
import com.kanjimastery.backend.service.LearnerHistory.Tally;
import com.kanjimastery.backend.service.MistakeTracker.Stage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

import static com.kanjimastery.backend.model.QuizDirection.KANJI_TO_READING;
import static com.kanjimastery.backend.model.QuizDirection.READING_TO_KANJI;

/**
 * Chọn từ và hướng hỏi cho trắc nghiệm theo {@link LearnerHistory} thay vì ngẫu nhiên đều. Từ chia ba nhóm: đang sửa
 * (vòng sửa từ sai của {@link MistakeTracker}, hôm nay chưa xong), từ mới (chưa từng trả lời) và ôn lại (đã gặp); từ
 * cứng đầu và từ đang sửa đã xong phần hôm nay thì nghỉ. Mỗi chế độ ({@link Mix}) chia lượt theo tỉ lệ riêng, nhóm nào
 * thiếu thì bù bằng nhóm khác theo thứ tự của chế độ đó.
 * <ul>
 *   <li>Đang sửa: từ chưa hỏi hôm nay trước, rồi từ lâu chưa gặp nhất - các từ sai được xoay vòng.</li>
 *   <li>Từ mới: giữ thứ tự của pool (trắc nghiệm theo bài xếp pool theo thứ tự bài).</li>
 *   <li>Ôn lại: thẻ đến hạn (quá hạn nhiều nhất) trước, rồi từ lâu chưa gặp nhất.</li>
 * </ul>
 * Cùng hạng thì bốc ngẫu nhiên; thứ tự câu trong lượt luôn được xáo. Người chưa có lịch sử thì mọi từ đều là từ mới.
 */
final class AdaptiveQuizPlanner {

    /** Từ còn ít lượt hỏi theo một hướng thì dựa thêm vào tỉ lệ sai chung của người học, tính như chừng này lượt. */
    static final double DIRECTION_PRIOR = 2;
    /** Hướng ít sai vẫn thỉnh thoảng được hỏi. */
    static final double DIRECTION_FLOOR = 0.1;

    /** Cách chia một lượt: phần từ đang sửa, phần từ mới, còn lại là ôn lại; nhóm thiếu thì bù theo {@code fillOrder}. */
    enum Mix {
        /** Cân bằng (mặc định): 20 câu = 6 đang sửa + 10 mới + 4 ôn lại. */
        BALANCED(0.30, 0.50, List.of(QuizWordGroup.NEW, QuizWordGroup.REVIEW, QuizWordGroup.FIXING)),
        /** Học từ mới: 20 câu = 3 đang sửa + 14 mới + 3 ôn lại. */
        NEW_WORDS(0.15, 0.70, List.of(QuizWordGroup.NEW, QuizWordGroup.REVIEW, QuizWordGroup.FIXING)),
        /** Sửa từ sai: 20 câu = 14 đang sửa + 3 mới + 3 ôn lại. */
        FIX_MISTAKES(0.70, 0.15, List.of(QuizWordGroup.FIXING, QuizWordGroup.REVIEW, QuizWordGroup.NEW));

        private final double fixingShare;
        private final double newShare;
        private final List<QuizWordGroup> fillOrder;

        Mix(double fixingShare, double newShare, List<QuizWordGroup> fillOrder) {
            this.fixingShare = fixingShare;
            this.newShare = newShare;
            this.fillOrder = fillOrder;
        }

        Map<QuizWordGroup, Integer> quotas(int target) {
            int fixing = (int) Math.round(target * fixingShare);
            int fresh = (int) Math.round(target * newShare);
            Map<QuizWordGroup, Integer> quotas = new EnumMap<>(QuizWordGroup.class);
            quotas.put(QuizWordGroup.FIXING, fixing);
            quotas.put(QuizWordGroup.NEW, fresh);
            quotas.put(QuizWordGroup.REVIEW, Math.max(target - fixing - fresh, 0));
            return quotas;
        }
    }

    /** Một từ được chọn và nhóm của nó (giao diện ghi "Từ mới"/"Đang sửa" lên câu hỏi). */
    record Pick(Kanji kanji, QuizWordGroup group) {
    }

    private AdaptiveQuizPlanner() {
    }

    /** Nghỉ hôm nay: từ cứng đầu (luyện ở trang Từ khó), hoặc đang sửa mà đã xong phần hôm nay. */
    static boolean resting(Kanji kanji, LearnerHistory history) {
        MistakeTracker.Status status = history.status(kanji.getId());
        return status.stage() == Stage.STUBBORN || status.stage() == Stage.FIXING && status.doneToday();
    }

    /** Nhóm của một từ - gọi sau khi đã bỏ các từ đang nghỉ ({@link #resting}). */
    static QuizWordGroup group(Kanji kanji, LearnerHistory history) {
        if (history.status(kanji.getId()).stage() != Stage.NORMAL) {
            return QuizWordGroup.FIXING;
        }
        return history.isNew(kanji.getId()) ? QuizWordGroup.NEW : QuizWordGroup.REVIEW;
    }

    /** Tối đa {@code count} từ của {@code pool} theo cách chia {@code mix}; ít hơn nếu không đủ từ không nghỉ. */
    static List<Pick> selectWords(List<Kanji> pool, int count, LearnerHistory history, Mix mix, RandomGenerator random) {
        Map<QuizWordGroup, List<Kanji>> groups = new EnumMap<>(QuizWordGroup.class);
        for (QuizWordGroup group : QuizWordGroup.values()) {
            groups.put(group, new ArrayList<>());
        }
        for (Kanji kanji : pool) {
            if (!resting(kanji, history)) {
                groups.get(group(kanji, history)).add(kanji);
            }
        }
        groups.put(QuizWordGroup.FIXING, ordered(groups.get(QuizWordGroup.FIXING), fixingOrder(history), random));
        groups.put(QuizWordGroup.REVIEW, ordered(groups.get(QuizWordGroup.REVIEW), reviewOrder(history), random));

        int available = groups.values().stream().mapToInt(List::size).sum();
        int target = Math.min(count, available);
        Map<QuizWordGroup, Integer> taken = new EnumMap<>(QuizWordGroup.class);
        List<Pick> chosen = new ArrayList<>(target);
        mix.quotas(target).forEach((group, quota) -> {
            List<Kanji> words = groups.get(group);
            int take = Math.min(quota, words.size());
            words.subList(0, take).forEach(kanji -> chosen.add(new Pick(kanji, group)));
            taken.put(group, take);
        });
        for (QuizWordGroup group : mix.fillOrder) {
            List<Kanji> words = groups.get(group);
            for (int i = taken.get(group); i < words.size() && chosen.size() < target; i++) {
                chosen.add(new Pick(words.get(i), group));
            }
        }
        Collections.shuffle(chosen, random);
        return chosen;
    }

    /**
     * Luyện riêng các từ người học tự chọn (trang Từ khó): không bỏ từ nào; từ chưa hỏi hôm nay trước, rồi từ lâu chưa
     * gặp nhất.
     */
    static List<Kanji> selectForPractice(List<Kanji> pool, int count, LearnerHistory history, RandomGenerator random) {
        List<Kanji> ordered = ordered(pool, fixingOrder(history), random);
        List<Kanji> chosen = new ArrayList<>(ordered.subList(0, Math.min(count, ordered.size())));
        Collections.shuffle(chosen, random);
        return chosen;
    }

    /**
     * Hướng hỏi cho từ có cách đọc, xác suất tỉ lệ với độ yếu của người học ở mỗi hướng với chính từ đó:
     * {@code (số lần sai + 2 × tỉ lệ sai chung theo hướng đó) / (số lần hỏi + 2) + 0,1}. Chưa có lịch sử thì 50/50.
     */
    static QuizDirection chooseDirection(Kanji kanji, LearnerHistory history, RandomGenerator random) {
        double toReading = weakness(kanji.getId(), KANJI_TO_READING, history);
        double toKanji = weakness(kanji.getId(), READING_TO_KANJI, history);
        return random.nextDouble() * (toReading + toKanji) < toReading ? KANJI_TO_READING : READING_TO_KANJI;
    }

    static double weakness(Long kanjiId, QuizDirection direction, LearnerHistory history) {
        Tally learner = history.directionTally(direction);
        double learnerErrorRate = (learner.errors() + 1.0) / (learner.answers() + 2.0);
        Tally word = history.tally(kanjiId, direction);
        return (word.errors() + DIRECTION_PRIOR * learnerErrorRate) / (word.answers() + DIRECTION_PRIOR) + DIRECTION_FLOOR;
    }

    /** Mức gấp ôn của thẻ: 0 nếu chưa đến hạn (hoặc chưa có thẻ), đến hạn thì 1 + tỉ lệ quá hạn. */
    static double urgency(Kanji kanji, LearnerHistory history) {
        UserKanjiSrs card = history.card(kanji.getId());
        if (card == null || card.getNextReviewAt().isAfter(history.now())) {
            return 0;
        }
        return 1 + DailySessionOrder.overdueRatio(card, history.now());
    }

    /** Từ chưa hỏi hôm nay trước, rồi từ lâu chưa gặp nhất. */
    private static Comparator<Kanji> fixingOrder(LearnerHistory history) {
        return Comparator.comparing((Kanji kanji) -> history.status(kanji.getId()).answersToday() > 0)
                .thenComparing(kanji -> history.lastAnsweredAt(kanji.getId()),
                        Comparator.nullsFirst(Comparator.naturalOrder()));
    }

    /** Thẻ đến hạn (quá hạn nhiều nhất) trước, rồi từ lâu chưa gặp nhất. */
    private static Comparator<Kanji> reviewOrder(LearnerHistory history) {
        return Comparator.comparingDouble((Kanji kanji) -> urgency(kanji, history)).reversed()
                .thenComparing(kanji -> history.lastAnsweredAt(kanji.getId()),
                        Comparator.nullsFirst(Comparator.naturalOrder()));
    }

    /** Xếp theo {@code order}; cùng hạng thì ngẫu nhiên (xáo trước rồi mới xếp - List.sort giữ nguyên thứ tự cùng hạng). */
    private static List<Kanji> ordered(List<Kanji> words, Comparator<Kanji> order, RandomGenerator random) {
        List<Kanji> ordered = new ArrayList<>(words);
        Collections.shuffle(ordered, random);
        ordered.sort(order);
        return ordered;
    }
}
