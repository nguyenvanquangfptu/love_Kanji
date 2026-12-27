package com.kanjimastery.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@AllArgsConstructor
public class SrsStatsResponse {
    private long totalCardsStarted;
    private long dueForReview;      // "Cần ôn": thẻ đã học và đến hạn - không tính từ mới chưa học lần nào
    private long stillLearning;     // "Đang học dở"
    private long deeplyMemorized;   // "Đã ghi nhớ sâu" (interval >= 21 ngày)
    private long hardWords;         // "Từ khó": từ cứng đầu (vòng sửa từ sai) và từ quên từ app.srs.hard-word-lapses lần trở lên
}
