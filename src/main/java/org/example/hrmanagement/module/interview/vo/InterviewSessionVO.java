package org.example.hrmanagement.module.interview.vo;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class InterviewSessionVO {
    private Long id;
    private Long applicationId;
    private String roomName;
    private String difficulty;
    private Integer maxRounds;
    private Integer currentRound;
    private String status;
    private Integer totalScore;
    private String jobTitle;
    private Long candidateUserId;
    /** 当前登录用户是否为本场候选人（用于双角色账号正确进房） */
    private Boolean amICandidate;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
}
