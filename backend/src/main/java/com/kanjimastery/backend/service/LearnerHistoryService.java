package com.kanjimastery.backend.service;

import com.kanjimastery.backend.model.QuizDirection;
import com.kanjimastery.backend.model.ReviewSource;
import com.kanjimastery.backend.model.UserKanjiSrs;
import com.kanjimastery.backend.repository.ReviewLogRepository;
import com.kanjimastery.backend.repository.ReviewLogRepository.DirectionStats;
import com.kanjimastery.backend.repository.ReviewLogRepository.QuizMistake;
import com.kanjimastery.backend.repository.ReviewLogRepository.WordAnswer;
import com.kanjimastery.backend.repository.ReviewLogRepository.WordDirectionStats;
import com.kanjimastery.backend.repository.UserKanjiSrsRepository;
import com.kanjimastery.backend.service.LearnerHistory.Tally;
import com.kanjimastery.backend.service.LearnerHistory.WordHistory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Đọc lịch sử học ({@link LearnerHistory}, đáp án từng chọn sai) cho cả một nhóm từ, không truy vấn theo từng từ. */
@Service
@RequiredArgsConstructor
public class LearnerHistoryService {

    /** Tỉ lệ sai theo hướng hỏi tính trên chừng này ngày gần nhất. */
    static final Duration DIRECTION_WINDOW = Duration.ofDays(30);
    /** Lần trả lời tính vào vòng sửa từ sai: không tính bài thi thử - câu thi sai có thể do ngữ pháp chứ không do từ. */
    static final List<ReviewSource> MISTAKE_SOURCES = List.of(ReviewSource.QUIZ, ReviewSource.FLASHCARD);

    private final UserKanjiSrsRepository srsRepository;
    private final ReviewLogRepository reviewLogRepository;
    private final StudyCalendar calendar;

    @Transactional(readOnly = true)
    public LearnerHistory load(Long userId, Collection<Long> kanjiIds) {
        LocalDateTime now = calendar.now();
        if (kanjiIds.isEmpty()) {
            return LearnerHistory.empty(now);
        }

        Map<Long, UserKanjiSrs> cards = srsRepository.findAllByUserIdAndKanjiIdIn(userId, kanjiIds).stream()
                .collect(Collectors.toMap(UserKanjiSrs::getKanjiId, Function.identity()));

        Map<Long, Map<QuizDirection, Tally>> byDirection = new HashMap<>();
        Map<Long, LocalDateTime> lastAnswered = new HashMap<>();
        for (WordDirectionStats row : reviewLogRepository.wordDirectionStats(userId, kanjiIds)) {
            Map<QuizDirection, Tally> directions = byDirection.computeIfAbsent(row.getKanjiId(), id -> new HashMap<>());
            if (row.getDirection() != null) {
                directions.put(row.getDirection(), new Tally(row.getAnswers(), row.getErrors()));
            }
            if (row.getLastAnsweredAt() != null) {
                lastAnswered.merge(row.getKanjiId(), row.getLastAnsweredAt(),
                        (first, second) -> first.isAfter(second) ? first : second);
            }
        }
        Map<Long, WordHistory> words = new HashMap<>();
        byDirection.forEach((kanjiId, directions) ->
                words.put(kanjiId, new WordHistory(directions, lastAnswered.get(kanjiId))));

        Map<QuizDirection, Tally> learnerDirections = reviewLogRepository.quizDirectionStats(userId, now.minus(DIRECTION_WINDOW))
                .stream()
                .filter(row -> row.getDirection() != null)
                .collect(Collectors.toMap(DirectionStats::getDirection, row -> new Tally(row.getAnswers(), row.getErrors())));

        Map<Long, MistakeTracker.Status> statuses = statuses(
                reviewLogRepository.answersSince(userId, kanjiIds, historyStart(), MISTAKE_SOURCES));

        return new LearnerHistory(now, cards, words, learnerDirections, statuses);
    }

    /** Số lần trả lời hôm nay (trắc nghiệm, lật thẻ) của từng từ đã trả lời - để biết còn được hỏi lại trong lượt không. */
    @Transactional(readOnly = true)
    public Map<Long, Integer> answersToday(Long userId, Collection<Long> kanjiIds) {
        if (kanjiIds.isEmpty()) {
            return Map.of();
        }
        return reviewLogRepository.answersSince(userId, kanjiIds, calendar.startOfToday(), MISTAKE_SOURCES).stream()
                .collect(Collectors.toMap(WordAnswer::getKanjiId, answer -> 1, Integer::sum));
    }

    /** Từ cứng đầu của người học (vòng sửa từ sai), từ mới thành cứng đầu gần đây nhất trước. */
    @Transactional(readOnly = true)
    public Map<Long, MistakeTracker.Status> stubbornWords(Long userId) {
        return statuses(reviewLogRepository.answersOfMissedWordsSince(userId, historyStart(), MISTAKE_SOURCES))
                .entrySet().stream()
                .filter(entry -> entry.getValue().stage() == MistakeTracker.Stage.STUBBORN)
                .sorted(Map.Entry.<Long, MistakeTracker.Status>comparingByValue(
                        (first, second) -> second.since().compareTo(first.since())))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (first, second) -> first,
                        LinkedHashMap::new));
    }

    /** Một đáp án sai người học từng chọn và số lần chọn. */
    public record PastMistake(String answer, long times) {
    }

    /**
     * Đáp án sai người học từng chọn trong trắc nghiệm: kanjiId -> hướng hỏi -> các đáp án, chọn nhiều lần nhất trước.
     * Một truy vấn cho cả bài.
     */
    @Transactional(readOnly = true)
    public Map<Long, Map<QuizDirection, List<PastMistake>>> pastMistakes(Long userId, Collection<Long> kanjiIds) {
        if (kanjiIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Map<QuizDirection, List<PastMistake>>> result = new HashMap<>();
        for (QuizMistake row : reviewLogRepository.quizMistakes(userId, kanjiIds)) {
            result.computeIfAbsent(row.getKanjiId(), id -> new HashMap<>())
                    .computeIfAbsent(row.getDirection(), direction -> new ArrayList<>())
                    .add(new PastMistake(row.getChosenAnswer(), row.getTimes()));
        }
        return result;
    }

    /** Đầu ngày học cũ nhất mà vòng sửa từ sai còn xét tới. */
    private LocalDateTime historyStart() {
        return calendar.startOf(calendar.today().minusDays(MistakeTracker.HISTORY_DAYS - 1));
    }

    /** Trạng thái vòng sửa từ sai theo kanjiId, từ các lần trả lời đã xếp theo từ rồi theo thời gian. */
    private Map<Long, MistakeTracker.Status> statuses(List<WordAnswer> answers) {
        LocalDate today = calendar.today();
        Map<Long, List<MistakeTracker.Answer>> byWord = new LinkedHashMap<>();
        for (WordAnswer answer : answers) {
            byWord.computeIfAbsent(answer.getKanjiId(), id -> new ArrayList<>())
                    .add(new MistakeTracker.Answer(calendar.dayOf(answer.getReviewedAt()),
                            Boolean.TRUE.equals(answer.getCorrect())));
        }
        Map<Long, MistakeTracker.Status> statuses = new HashMap<>();
        byWord.forEach((kanjiId, wordAnswers) -> statuses.put(kanjiId, MistakeTracker.status(wordAnswers, today)));
        return statuses;
    }
}
