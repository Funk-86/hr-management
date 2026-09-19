package org.example.hrmanagement.module.interview.vo;

import lombok.Data;

@Data
public class InterviewReportVO {
    private Long sessionId;
    private Integer totalScore;
    private Object dimensions;
    private Object strengths;
    private Object weaknesses;
    private Object suggestions;
    private Object highlights;
    private String rawJson;
}
