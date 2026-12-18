package com.campus.qa.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("course_document")
public class CourseDocument {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long courseId;
    private Long uploaderId;
    private String title;
    private String originalName;
    private String storedPath;
    private String fileType;
    private Long sizeBytes;
    private Integer pageCount;
    private String status;
    private String parseError;
    private Integer chunkCount;
    private String checksum;
    private String visibility;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
