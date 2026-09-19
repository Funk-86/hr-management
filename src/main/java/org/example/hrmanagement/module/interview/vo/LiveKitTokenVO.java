package org.example.hrmanagement.module.interview.vo;

import lombok.Data;

@Data
public class LiveKitTokenVO {
    private String url;
    private String token;
    private String roomName;
    private String identity;
    private Boolean configured;
    /** 本场是否以候选人身份推流 */
    private Boolean amICandidate;
}
