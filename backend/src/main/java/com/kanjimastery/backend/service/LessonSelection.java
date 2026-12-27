package com.kanjimastery.backend.service;

import com.kanjimastery.backend.exception.BadRequestException;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Nhiều bài người học chọn cùng lúc (Học bài → Chọn nhiều bài), dùng chung cho tìm từ, trắc nghiệm và ôn tập theo bài:
 * bỏ trùng và giới hạn số bài để một request không quét quá nhiều từ.
 */
public final class LessonSelection {

    /** Một nhóm 100 bài N2 theo số từ (khoảng 300 từ); cả cấp N3 (44 bài) cũng nằm gọn trong giới hạn này. */
    public static final int MAX_LESSONS = 100;

    private LessonSelection() {
    }

    /** Các bài đã chọn, mỗi bài một lần; null hoặc rỗng = không lọc theo nhiều bài. */
    public static List<Long> of(Collection<Long> tagIds) {
        if (tagIds == null) {
            return List.of();
        }
        List<Long> lessons = tagIds.stream().filter(Objects::nonNull).distinct().toList();
        if (lessons.size() > MAX_LESSONS) {
            throw new BadRequestException("Mỗi lần chọn tối đa " + MAX_LESSONS + " bài (đang chọn " + lessons.size() + ")");
        }
        return lessons;
    }
}
