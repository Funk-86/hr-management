package com.funk.hrmanagement.module.interview.service;

import com.funk.hrmanagement.module.interview.dto.CreateInterviewDTO;
import com.funk.hrmanagement.module.interview.dto.ProctorEventsDTO;
import com.funk.hrmanagement.module.interview.entity.InterviewAlert;
import com.funk.hrmanagement.module.interview.entity.InterviewMessage;
import com.funk.hrmanagement.module.interview.entity.InterviewProctorEvent;
import com.funk.hrmanagement.module.interview.entity.InterviewRecording;
import com.funk.hrmanagement.module.interview.vo.InterviewReportVO;
import com.funk.hrmanagement.module.interview.vo.InterviewSessionVO;
import com.funk.hrmanagement.module.interview.vo.LiveKitTokenVO;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.UUID;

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
    InterviewAlert sendAlert(Long id, String content);
    List<InterviewAlert> listAlerts(Long id, Long afterId);
    InterviewRecording uploadRecording(Long id, MultipartFile file, Integer durationSec);
    long uploadPart(Long id, UUID upload, long offset, MultipartFile file);
    InterviewRecording finishUpload(Long id, UUID upload, long totalBytes, int durationSec);
    List<InterviewRecording> listRecordings(Long id);
    InterviewRecording getRecordingMeta(Long sessionId, Long recordingId);
    org.springframework.core.io.Resource loadRecordingFile(Long sessionId, Long recordingId);
}
