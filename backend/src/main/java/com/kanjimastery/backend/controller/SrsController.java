package com.kanjimastery.backend.controller;

import com.kanjimastery.backend.dto.AddSrsCardsRequest;
import com.kanjimastery.backend.dto.AddSrsCardsResponse;
import com.kanjimastery.backend.dto.DailyCardResponse;
import com.kanjimastery.backend.dto.DailyPlanResponse;
import com.kanjimastery.backend.dto.TodayProgressResponse;
import com.kanjimastery.backend.dto.HardWordsResponse;
import com.kanjimastery.backend.dto.NoteRequest;
import com.kanjimastery.backend.dto.ReviewRequest;
import com.kanjimastery.backend.dto.ReviewResponse;
import com.kanjimastery.backend.dto.SrsStatsResponse;
import com.kanjimastery.backend.dto.SrsTagStatusResponse;
import com.kanjimastery.backend.model.User;
import com.kanjimastery.backend.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.kanjimastery.backend.model.Kanji;
import com.kanjimastery.backend.service.SrsService;
import com.kanjimastery.backend.service.StudyPlanService;
import java.util.List;

@RestController
@RequestMapping("/api/v1/srs")
@RequiredArgsConstructor
@Tag(name = "SRS (Spaced Repetition)", description = "Ôn tập Kanji theo thuật toán SuperMemo SM-2")
public class SrsController {

    private final SrsService srsService;
    private final StudyPlanService studyPlanService;
    private final UserService userService;

    @Operation(summary = "Thẻ của phiên ôn hôm nay",
            description = "Thẻ đến hạn, dễ quên nhất trước, vừa với kế hoạch hôm nay. extra=true: mọi thẻ đến hạn. "
                    + "tagIds=1,2,3: chỉ thẻ đến hạn của các bài đã chọn (không cắt theo kế hoạch).")
    @GetMapping("/daily-cards")
    public ResponseEntity<Page<DailyCardResponse>> getDailyCards(
            Authentication authentication,
            @PageableDefault(size = 20) Pageable pageable,
            @RequestParam(required = false, defaultValue = "false") boolean extra,
            @RequestParam(required = false) List<Long> tagIds) {
        Long userId = currentUserId(authentication);
        return ResponseEntity.ok(srsService.getDailyCards(userId, pageable, extra, tagIds));
    }

    @Operation(summary = "Kế hoạch ôn hôm nay",
            description = "Số thẻ ôn và số từ mới của phiên hôm nay, vừa với thời gian ôn mỗi ngày của người học (đo từ nhịp ôn thật), "
                    + "cùng số thẻ/từ mới để dành cho các ngày sau.")
    @GetMapping("/daily-plan")
    public ResponseEntity<DailyPlanResponse> getDailyPlan(Authentication authentication) {
        return ResponseEntity.ok(studyPlanService.today(currentUserId(authentication)));
    }

    @Operation(summary = "Hôm nay đã học gì",
            description = "Số lượt chấm thẻ ôn, các từ vừa ôn bằng thẻ (gần nhất trước) và số câu trắc nghiệm đã làm "
                    + "trong ngày học hôm nay - cho trang Học hôm nay.")
    @GetMapping("/today")
    public ResponseEntity<TodayProgressResponse> getToday(Authentication authentication) {
        return ResponseEntity.ok(studyPlanService.progressToday(currentUserId(authentication)));
    }

    @Operation(summary = "Chấm điểm ôn tập (SM-2)",
            description = "Nhận đánh giá rating (1 Quên, 2 Khó, 3 Nhớ, 4 Dễ), tính lại easinessFactor/interval theo SuperMemo SM-2, cập nhật lịch ôn tiếp theo và ghi lại lần ôn. Tự tạo bản ghi SRS nếu đây là lần ôn đầu tiên của Kanji này.")
    @PostMapping("/review")
    public ResponseEntity<ReviewResponse> submitReview(
            Authentication authentication,
            @Valid @RequestBody ReviewRequest request) {
        Long userId = currentUserId(authentication);
        return ResponseEntity.ok(srsService.submitReview(userId, request));
    }

    @Operation(summary = "Hoàn tác lần chấm thẻ gần nhất của một từ",
            description = "Thẻ trở về đúng trạng thái trước lần chấm (SM-2, FSRS, ngày đến hạn, số lần quên) và lần chấm bị xoá "
                    + "khỏi lịch sử ôn. Chỉ được khi đó vẫn là lần trả lời mới nhất của từ và chưa quá app.srs.undo-minutes "
                    + "phút; gọi lần lượt cho từng từ để hoàn tác nhiều thẻ.")
    @PostMapping("/cards/{kanjiId}/undo-review")
    public ResponseEntity<Void> undoReview(Authentication authentication, @PathVariable Long kanjiId) {
        srsService.undoReview(currentUserId(authentication), kanjiId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Thêm từ vào lịch ôn tập",
            description = "Đưa danh sách từ (cả một bài, hoặc các từ làm sai trong trắc nghiệm) vào lịch ôn SRS, đến hạn ôn ngay. Từ đã có trong lịch ôn giữ nguyên tiến độ, nên gọi lại nhiều lần vẫn an toàn.")
    @PostMapping("/cards")
    public ResponseEntity<AddSrsCardsResponse> addCards(
            Authentication authentication,
            @Valid @RequestBody AddSrsCardsRequest request) {
        Long userId = currentUserId(authentication);
        return ResponseEntity.ok(srsService.addCards(userId, request.getKanjiIds()));
    }

    @Operation(summary = "Trạng thái ôn tập của một hay nhiều bài (tag)",
            description = "tagId=5 (một bài) hoặc tagIds=1,2,3 (Chọn nhiều bài): số từ, số từ đã có trong lịch ôn, số thẻ đã "
                    + "đến hạn.")
    @GetMapping("/cards/status")
    public ResponseEntity<SrsTagStatusResponse> getTagStatus(
            Authentication authentication,
            @RequestParam(required = false) Long tagId,
            @RequestParam(required = false) List<Long> tagIds) {
        Long userId = currentUserId(authentication);
        List<Long> lessons = tagIds != null && !tagIds.isEmpty() ? tagIds
                : tagId != null ? List.of(tagId) : List.of();
        return ResponseEntity.ok(srsService.getLessonsStatus(userId, lessons));
    }

    @Operation(summary = "Lưu ghi chú/cách nhớ riêng cho một từ trong Ôn tập", description = "Để trống là xoá ghi chú.")
    @PutMapping("/cards/{kanjiId}/note")
    public ResponseEntity<Void> saveNote(
            Authentication authentication,
            @PathVariable Long kanjiId,
            @Valid @RequestBody NoteRequest request) {
        srsService.saveNote(currentUserId(authentication), kanjiId, request.getNote());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Danh sách từ khó",
            description = "Những từ người học đã quên (sau khi đã học) từ app.srs.hard-word-lapses lần trở lên, quên nhiều lần nhất trước.")
    @GetMapping("/hard-words")
    public ResponseEntity<HardWordsResponse> getHardWords(Authentication authentication) {
        return ResponseEntity.ok(srsService.getHardWords(currentUserId(authentication)));
    }

    @GetMapping("/stats")
    public ResponseEntity<SrsStatsResponse> getStats(Authentication authentication) {
        Long userId = currentUserId(authentication);
        return ResponseEntity.ok(srsService.getStats(userId));
    }

    private Long currentUserId(Authentication authentication) {
        User user = userService.getByUsername(authentication.getName());
        return user.getId();
    }
}
