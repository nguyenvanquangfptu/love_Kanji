package com.kanjimastery.backend.controller;

import com.kanjimastery.backend.dto.QuizAnswerRequest;
import com.kanjimastery.backend.dto.QuizAnswerResponse;
import com.kanjimastery.backend.dto.QuizQuestionResponse;
import com.kanjimastery.backend.service.QuizAnswerService;
import com.kanjimastery.backend.service.LessonSelection;
import com.kanjimastery.backend.service.QuizService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/quiz")
@RequiredArgsConstructor
@Tag(name = "Quiz", description = "Trắc nghiệm ôn tập từ vựng theo tag/cấp độ; kết quả từng câu được ghi lại và cập nhật lịch ôn")
public class QuizController {

    private final QuizService quizService;
    private final QuizAnswerService quizAnswerService;

    @Operation(summary = "Sinh bộ câu hỏi trắc nghiệm từ danh sách từ vựng lọc theo tag và/hoặc cấp độ JLPT",
            description = "Chọn từ theo vòng sửa từ sai: từ đang sửa (sai gần đây, chưa nhớ lại đủ 3 ngày), từ mới (chưa "
                    + "từng trả lời, lấy theo thứ tự bài) và từ ôn lại; từ cứng đầu (sai ở 3 ngày) và từ đã xong phần "
                    + "hôm nay thì nghỉ - hết từ để hỏi thì trả 400. mode=adaptive (mặc định, cân bằng): 30% đang sửa, "
                    + "50% mới, 20% ôn lại. mode=new (học từ mới): 15% / 70% / 15%. mode=fix (sửa từ sai): 70% / 15% / "
                    + "15%. Hướng hỏi nghiêng về chiều người học hay sai. mode=random: chọn từ và hướng hỏi ngẫu nhiên "
                    + "đều, không bỏ từ nào. Mỗi câu có group (vì sao được chọn) và retryAllowed (sai thì được hỏi lại "
                    + "một lần trong lượt mà không quá 5 lần trả lời từ đó trong ngày). "
                    + "hardWords=true: chỉ lấy từ khó của người học, kể cả từ cứng đầu (bỏ qua tagId/level). "
                    + "kanjiIds=1,2,3: hỏi đúng các từ này, vd. các từ làm sai trong một bài thi (bỏ qua các bộ lọc khác). "
                    + "tagIds=1,2,3: từ của các bài đã chọn (tối đa " + LessonSelection.MAX_LESSONS + " bài). "
                    + "answer=typing: hiện chữ Hán, người học tự gõ cách đọc (chỉ từ có chữ Hán; không gửi cách đọc trước). "
                    + "answer=cloze: câu ví dụ che mất từ, chọn từ điền vào (chỉ từ đã có câu ví dụ). "
                    + "answer=listening: nghe cách đọc (giọng đọc trình duyệt) rồi chọn nghĩa, không có câu ví dụ.")
    @GetMapping("/generate")
    public ResponseEntity<List<QuizQuestionResponse>> generate(
            Authentication authentication,
            @RequestParam(required = false) Long tagId,
            @RequestParam(required = false) String level,
            @RequestParam(required = false, defaultValue = "10") Integer size,
            @RequestParam(required = false, defaultValue = QuizService.MODE_ADAPTIVE) String mode,
            @RequestParam(required = false, defaultValue = "false") boolean hardWords,
            @RequestParam(required = false) List<Long> kanjiIds,
            @RequestParam(required = false) List<Long> tagIds,
            @RequestParam(required = false, defaultValue = QuizService.ANSWER_CHOICE) String answer) {
        return ResponseEntity.ok(quizService.generate(authentication.getName(), tagId, level, size, mode, hardWords,
                kanjiIds, tagIds, answer));
    }

    @Operation(summary = "Gửi kết quả một câu trắc nghiệm",
            description = "Server tự chấm theo kanjiId + direction rồi cập nhật lịch ôn: làm sai thì từ được đưa vào Ôn tập "
                    + "(đã có thì học lại từ đầu); làm đúng khi thẻ đã đến hạn thì tính là một lần ôn, mức độ nhớ suy từ "
                    + "thời gian trả lời so với chính người học; làm đúng khi chưa đến hạn thì chỉ ghi lại.")
    @PostMapping("/answers")
    public ResponseEntity<QuizAnswerResponse> submitAnswer(
            Authentication authentication,
            @Valid @RequestBody QuizAnswerRequest request) {
        return ResponseEntity.ok(quizAnswerService.submit(authentication.getName(), request));
    }
}
