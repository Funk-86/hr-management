package org.example.hrmanagement.module.interview.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.result.Result;
import org.example.hrmanagement.module.interview.dto.CreateInterviewDTO;
import org.example.hrmanagement.module.interview.dto.InterviewAnswerDTO;
import org.example.hrmanagement.module.interview.dto.ProctorEventsDTO;
import org.example.hrmanagement.module.interview.entity.InterviewMessage;
import org.example.hrmanagement.module.interview.entity.InterviewProctorEvent;
import org.example.hrmanagement.module.interview.entity.InterviewRecording;
import org.example.hrmanagement.module.interview.service.InterviewService;
import org.example.hrmanagement.module.interview.vo.InterviewReportVO;
import org.example.hrmanagement.module.interview.vo.InterviewSessionVO;
import org.example.hrmanagement.module.interview.vo.LiveKitTokenVO;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@Tag(name = "AI模拟面试")
@RestController
@RequestMapping("/interviews")
@RequiredArgsConstructor
public class InterviewController {

    private final InterviewService interviewService;

    @Operation(summary = "创建面试会话")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER')")
    @PostMapping
    public Result<InterviewSessionVO> create(@Valid @RequestBody CreateInterviewDTO dto) {
        return Result.success(interviewService.create(dto));
    }

    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @GetMapping("/{id}")
    public Result<InterviewSessionVO> get(@PathVariable Long id) {
        return Result.success(interviewService.get(id));
    }

    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @GetMapping("/{id}/token")
    public Result<LiveKitTokenVO> token(@PathVariable Long id) {
        return Result.success(interviewService.token(id));
    }

    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @GetMapping("/{id}/messages")
    public Result<List<InterviewMessage>> messages(@PathVariable Long id) {
        return Result.success(interviewService.listMessages(id));
    }

    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @GetMapping(value = "/{id}/opening", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter opening(@PathVariable Long id) {
        return interviewService.opening(id);
    }

    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @PostMapping(value = "/{id}/messages", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter answer(@PathVariable Long id, @Valid @RequestBody InterviewAnswerDTO dto) {
        return interviewService.answer(id, dto.getContent());
    }

    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @PostMapping("/{id}/complete")
    public Result<InterviewReportVO> complete(@PathVariable Long id) {
        return Result.success(interviewService.complete(id));
    }

    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @GetMapping("/{id}/report")
    public Result<InterviewReportVO> report(@PathVariable Long id) {
        return Result.success(interviewService.report(id));
    }

    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @PostMapping("/{id}/proctor/events")
    public Result<Void> proctor(@PathVariable Long id, @RequestBody ProctorEventsDTO dto) {
        interviewService.reportProctor(id, dto);
        return Result.success();
    }

    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @GetMapping("/{id}/proctor/events")
    public Result<List<InterviewProctorEvent>> listProctor(@PathVariable Long id) {
        return Result.success(interviewService.listProctor(id));
    }

    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @PostMapping("/{id}/recording")
    public Result<InterviewRecording> uploadRecording(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) Integer durationSec) {
        return Result.success(interviewService.uploadRecording(id, file, durationSec));
    }

    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @GetMapping("/{id}/recording")
    public Result<List<InterviewRecording>> listRecordings(@PathVariable Long id) {
        return Result.success(interviewService.listRecordings(id));
    }

    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @GetMapping("/{id}/recording/{recId}/file")
    public ResponseEntity<Resource> recordingFile(@PathVariable Long id, @PathVariable Long recId) {
        Resource resource = interviewService.loadRecordingFile(id, recId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"recording-" + recId + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(resource);
    }
}
