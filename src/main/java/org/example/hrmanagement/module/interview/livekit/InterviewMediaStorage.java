package org.example.hrmanagement.module.interview.livekit;

import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.exception.BusinessException;
import org.example.hrmanagement.module.recruit.config.RecruitProperties;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class InterviewMediaStorage {

    private final LiveKitProperties liveKitProperties;
    private final RecruitProperties recruitProperties;

    public String saveRecording(Long sessionId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("录制文件不能为空");
        }
        String ext = extension(file.getOriginalFilename());
        String relative = "session-" + sessionId + "/" + UUID.randomUUID() + ext;
        Path dir = Paths.get(liveKitProperties.getRecordingDir()).toAbsolutePath().normalize();
        Path target = dir.resolve(relative).normalize();
        if (!target.startsWith(dir)) {
            throw new BusinessException("非法文件路径");
        }
        try {
            Files.createDirectories(target.getParent());
            file.transferTo(target);
            return relative.replace('\\', '/');
        } catch (IOException e) {
            throw new BusinessException("保存录制失败");
        }
    }

    public Path resolveRecording(String relativePath) {
        Path dir = Paths.get(liveKitProperties.getRecordingDir()).toAbsolutePath().normalize();
        Path target = dir.resolve(relativePath).normalize();
        if (!target.startsWith(dir)) {
            throw new BusinessException("非法文件路径");
        }
        return target;
    }

    public String saveResume(Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("简历文件不能为空");
        }
        String ext = extension(file.getOriginalFilename());
        String relative = "user-" + userId + "/" + UUID.randomUUID() + ext;
        Path dir = Paths.get(recruitProperties.getResumeDir()).toAbsolutePath().normalize();
        Path target = dir.resolve(relative).normalize();
        if (!target.startsWith(dir)) {
            throw new BusinessException("非法文件路径");
        }
        try {
            Files.createDirectories(target.getParent());
            file.transferTo(target);
            return relative.replace('\\', '/');
        } catch (IOException e) {
            throw new BusinessException("保存简历失败");
        }
    }

    private String extension(String filename) {
        if (!StringUtils.hasText(filename) || !filename.contains(".")) {
            return "";
        }
        return filename.substring(filename.lastIndexOf('.')).toLowerCase();
    }
}
