package com.campus.qa.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class AskResponseVO {
    private Long logId;
    private String answerSource;
    private String answer;
    private FaqMatchVO faq;
    private Integer latencyMs;
    private List<PassageVO> passages = new ArrayList<>();
}
