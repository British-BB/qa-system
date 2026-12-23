package com.campus.qa.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class StatsOverviewVO {
    private List<StatusCountVO> documentsByStatus = new ArrayList<>();
    private long totalDocuments;
    private long indexedDocuments;
    private long pendingDocuments;
    private long failedDocuments;
    private long chunkCount;

    private long totalQuestions;
    private List<DailyCountVO> questionsByDay = new ArrayList<>();
    private List<SourceCountVO> answerSources = new ArrayList<>();
    private double noResultRate;
    private double faqHitRate;
    private long lowSatisfactionCount;
    private double lowSatisfactionRate;
    private long medianLatencyMs;

    private List<TopQuestionVO> topQuestions = new ArrayList<>();
    private List<TopDocumentVO> topDocuments = new ArrayList<>();
}
