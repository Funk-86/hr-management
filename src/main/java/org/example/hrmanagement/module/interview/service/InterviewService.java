package org.example.hrmanagement.module.interview.service;

import org.example.hrmanagement.module.interview.dto.CreateInterviewDTO;
import org.example.hrmanagement.module.interview.dto.ProctorEventsDTO;
import org.example.hrmanagement.module.interview.entity.InterviewMessage;
import org.example.hrmanagement.module.interview.entity.InterviewProctorEvent;
import org.example.hrmanagement.module.interview.entity.InterviewRecording;
import org.example.hrmanagement.module.interview.vo.InterviewReportVO;
import org.example.hrmanagement.module.interview.vo.InterviewSessionVO;
import org.example.hrmanagement.module.interview.vo.LiveKitTokenVO;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

public interface InterviewService {
    InterviewSessionVO create(CreateInterviewDTO dto);
    InterviewSessionVO get(Long id);
    LiveKitTokenVO token(Long id);
    List<InterviewMessage> listMessages(Long id);
    SseEmitter opening(Long id);
    SseEmitter answer(Long id, String content);
    InterviewReportVO complete(Long id);
    InterviewReportVO report(Long id);
    void reportProctor(Long id, ProctorEventsDTO dto);
    List<InterviewProctorEvent> listProctor(Long id);
    InterviewRecording uploadRecording(Long id, MultipartFile file, Integer durationSec);
    List<InterviewRecording> listRecordings(Long id);
    org.springframework.core.io.Resource loadRecordingFile(Long sessionId, Long recordingId);
}
