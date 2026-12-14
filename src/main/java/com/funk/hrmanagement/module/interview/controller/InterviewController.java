package com.funk.hrmanagement.module.interview.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.result.Result;
import com.funk.hrmanagement.module.interview.dto.CreateInterviewDTO;
import com.funk.hrmanagement.module.interview.dto.InterviewAlertDTO;
import com.funk.hrmanagement.module.interview.dto.InterviewAnswerDTO;
import com.funk.hrmanagement.module.interview.dto.ProctorEventsDTO;
import com.funk.hrmanagement.module.interview.entity.InterviewAlert;
import com.funk.hrmanagement.module.interview.entity.InterviewMessage;
import com.funk.hrmanagement.module.interview.entity.InterviewProctorEvent;
import com.funk.hrmanagement.module.interview.entity.InterviewRecording;
import com.funk.hrmanagement.module.interview.service.InterviewService;
import com.funk.hrmanagement.module.interview.vo.InterviewReportVO;
import com.funk.hrmanagement.module.interview.vo.InterviewSessionVO;
import com.funk.hrmanagement.module.interview.vo.LiveKitTokenVO;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.UUID;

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
    public SseEmitter opening(@PathVariable Long id, jakarta.servlet.http.HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        return interviewService.opening(id);
    }

    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @PostMapping(value = "/{id}/messages", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter answer(@PathVariable Long id, @Valid @RequestBody InterviewAnswerDTO dto,
                             jakarta.servlet.http.HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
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

    @Operation(summary = "面试官发送监考提醒（求职者可见）")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER')")
    @PostMapping("/{id}/alerts")
    public Result<InterviewAlert> sendAlert(@PathVariable Long id, @Valid @RequestBody InterviewAlertDTO dto) {
        return Result.success(interviewService.sendAlert(id, dto.getContent()));
    }

    @Operation(summary = "拉取监考提醒（可按 afterId 增量）")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @GetMapping("/{id}/alerts")
    public Result<List<InterviewAlert>> listAlerts(
            @PathVariable Long id,
            @RequestParam(required = false) Long afterId) {
        return Result.success(interviewService.listAlerts(id, afterId));
    }

    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @PostMapping("/{id}/recording")
    public Result<InterviewRecording> uploadRecording(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) Integer durationSec) {
        return Result.success(interviewService.uploadRecording(id, file, durationSec));
    }

    @Operation(summary = "按字节偏移续传候选人录像，返回下一片偏移量")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @PostMapping("/{id}/recording/{upload}/parts")
    public Result<Long> uploadPart(@PathVariable Long id, @PathVariable UUID upload,
                                   @RequestParam long offset, @RequestParam("file") MultipartFile file) {
        return Result.success(interviewService.uploadPart(id, upload, offset, file));
    }

    @Operation(summary = "确认录像完整并保存，重复确认返回同一条记录")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER','INTERVIEWER','CANDIDATE')")
    @PostMapping("/{id}/recording/{upload}/finish")
    public Result<InterviewRecording> finishUpload(@PathVariable Long id, @PathVariable UUID upload,
                                                   @RequestParam long totalBytes, @RequestParam int durationSec) {
        return Result.success(interviewService.finishUpload(id, upload, totalBytes, durationSec));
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
        InterviewRecording meta = interviewService.getRecordingMeta(id, recId);
        MediaType mediaType = resolveRecordingMediaType(meta);
        String suffix = "mp4".equalsIgnoreCase(mediaType.getSubtype()) ? ".mp4" : ".webm";
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"recording-" + recId + suffix + "\"")
                .contentType(mediaType);
        try {
            long len = resource.contentLength();
            if (len >= 0) {
                builder.contentLength(len);
            }
        } catch (Exception ignore) {
            // 忽略
        }
        return builder.body(resource);
    }

    private static MediaType resolveRecordingMediaType(InterviewRecording meta) {
        String path = meta == null ? null : meta.getFilePath();
        String ct = meta == null ? null : meta.getContentType();
        if (StringUtils.hasText(ct)
                && !MediaType.APPLICATION_OCTET_STREAM_VALUE.equalsIgnoreCase(ct)) {
            try {
                MediaType parsed = MediaType.parseMediaType(ct);
                if (parsed.getType().equalsIgnoreCase("video")) {
                    return parsed;
                }
            } catch (Exception ignore) {
                // 继续落到下一分支
            }
        }
        if (path != null) {
            String lower = path.toLowerCase();
            if (lower.endsWith(".webm")) {
                return MediaType.parseMediaType("video/webm");
            }
            if (lower.endsWith(".mp4")) {
                return MediaType.parseMediaType("video/mp4");
            }
        }
        return MediaType.parseMediaType("video/webm");
    }
}
