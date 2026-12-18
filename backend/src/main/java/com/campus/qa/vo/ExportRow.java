package com.campus.qa.vo;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

/** One exported row of the query log (Excel columns are written in this field order). */
@Data
public class ExportRow {

    @ExcelProperty("Log ID")
    private Long id;

    @ExcelProperty("Username")
    @ColumnWidth(16)
    private String username;

    @ExcelProperty("Real Name")
    @ColumnWidth(16)
    private String realName;

    @ExcelProperty("Course")
    @ColumnWidth(28)
    private String courseName;

    @ExcelProperty("Question")
    @ColumnWidth(48)
    private String question;

    @ExcelProperty("Normalized Question")
    @ColumnWidth(48)
    private String normalizedQuestion;

    @ExcelProperty("Mode")
    private String mode;

    @ExcelProperty("Answer Source")
    private String answerSource;

    @ExcelProperty("Answer")
    @ColumnWidth(60)
    private String answerText;

    @ExcelProperty("Passages")
    private Integer passageCount;

    @ExcelProperty("Latency (ms)")
    private Integer latencyMs;

    @ExcelProperty("Feedback")
    private String feedback;

    @ExcelProperty("Created At")
    @ColumnWidth(20)
    private String createdAt;
}
