package com.campus.qa.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("qa_citation")
public class QaCitation {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long qaLogId;
    private Long chunkId;
    private Integer rankNo;
    private BigDecimal score;
}
