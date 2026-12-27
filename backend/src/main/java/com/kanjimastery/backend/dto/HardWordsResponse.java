package com.kanjimastery.backend.dto;

import com.kanjimastery.backend.model.QuizDirection;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
@AllArgsConstructor
public class HardWordsResponse {
    /** Quên từ chừng này lần trở lên là từ khó. */
    private int lapseThreshold;
    /** Sai ở chừng này ngày khác nhau trong một đợt sửa (trắc nghiệm, lật thẻ) thì thành từ cứng đầu. */
    private int stubbornMissedDays;
    /** Từ cứng đầu trước (mới thành cứng đầu gần đây nhất trước), rồi từ quên nhiều lần nhất. */
    private List<Word> words;

    @Getter
    @Builder
    @AllArgsConstructor
    public static class Word {
        private KanjiResponse kanji;
        private int lapseCount;
        private LocalDateTime nextReviewAt;
        private String personalNote;
        /** Từ cứng đầu: tạm không vào trắc nghiệm tự chọn từ, luyện riêng ở đây. */
        private boolean stubborn;
        /** Từ cứng đầu: số ngày đã sai kể từ đầu đợt sửa. */
        private int missedDays;
        /** Từ cứng đầu: còn thiếu bấy nhiêu ngày nhớ (không sai lần nào trong ngày) để trở lại bình thường. */
        private int goodDaysNeeded;
        /** Đáp án sai người học chọn nhiều nhất khi được hỏi từ này; null nếu chưa từng chọn sai trong trắc nghiệm. */
        private String confusedWith;
        /** Số lần đã chọn {@link #confusedWith}. */
        private int confusedTimes;
        /** Hướng hỏi khi chọn nhầm {@link #confusedWith} - để biết đáp án đó là chữ Nhật hay nghĩa tiếng Việt. */
        private QuizDirection confusedDirection;
    }
}
