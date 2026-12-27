package com.kanjimastery.backend.model;

/** Vì sao một từ được chọn vào lượt trắc nghiệm (khi app tự chọn từ theo chế độ). */
public enum QuizWordGroup {
    /** Đang sửa: sai gần đây, chưa nhớ lại đủ số ngày. */
    FIXING,
    /** Chưa từng trả lời lần nào. */
    NEW,
    /** Đã gặp, không đang sửa. */
    REVIEW
}
