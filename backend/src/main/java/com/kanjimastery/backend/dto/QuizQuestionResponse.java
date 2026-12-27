package com.kanjimastery.backend.dto;

import com.kanjimastery.backend.model.QuizDirection;
import com.kanjimastery.backend.model.QuizWordGroup;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuizQuestionResponse {
    private Long kanjiId;
    private QuizDirection direction;
    /** Từ cần hỏi: dạng Kanji (KANJI_TO_READING, MEANING) hoặc hiragana (READING_TO_KANJI). */
    private String prompt;
    /** Câu ví dụ kiểu đề JLPT có chứa nguyên văn {@link #prompt} (để gạch chân); null nếu chưa có câu. */
    private String sentence;
    /**
     * {@link #sentence} chia đoạn kèm furigana; null nếu không có câu. Câu hỏi cách đọc (KANJI_TO_READING,
     * TYPE_READING) không có furigana của từ được hỏi.
     */
    private List<RubySegment> sentenceRuby;
    private List<String> choices;
    private int correctIndex;
    /** Hiển thị sau khi trả lời để người học ôn thêm. */
    private String character;
    private String reading;
    private String meaning;
    /** Đáp án sai người học từng chọn nhiều nhất cho từ này theo hướng hỏi này, có mặt trong {@link #choices}; null nếu chưa từng nhầm. */
    private String personalTrap;
    /** Số lần đã chọn {@link #personalTrap}. */
    private int personalTrapCount;
    /** Khi {@link #personalTrap} là cách viết của một từ có thật: cách đọc và nghĩa của từ đó, để so sánh. */
    private String personalTrapReading;
    private String personalTrapMeaning;
    /** Vì sao từ này được chọn (chế độ tự chọn từ); null khi chọn ngẫu nhiên hoặc theo danh sách người học chọn. */
    private QuizWordGroup group;
    /** Sai câu này thì được hỏi lại một lần trong lượt - từ chưa gần tới giới hạn số lần trả lời mỗi ngày. */
    private boolean retryAllowed;
}
