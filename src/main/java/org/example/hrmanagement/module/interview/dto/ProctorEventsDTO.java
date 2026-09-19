package org.example.hrmanagement.module.interview.dto;

import lombok.Data;
import java.util.List;

@Data
public class ProctorEventsDTO {
    private List<ProctorEventItem> events;

    @Data
    public static class ProctorEventItem {
        private String eventType;
        private String detail;
        private String occurredAt;
    }
}
