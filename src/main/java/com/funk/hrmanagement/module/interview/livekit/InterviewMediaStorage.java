package com.funk.hrmanagement.module.interview.livekit;

import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.module.recruit.config.RecruitProperties;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class InterviewMediaStorage {

    private final LiveKitProperties liveKitProperties;
    private final RecruitProperties recruitProperties;

    private static final Set<String> VIDEO_EXT = Set.of(".webm", ".mp4", ".mov", ".mkv", ".m4v");

    public String saveRecording(Long sessionId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("录制文件不能为空");
        }
        String ext = extension(file.getOriginalFilename());
        if (!VIDEO_EXT.contains(ext)) {
            throw new BusinessException("仅支持 webm、mp4、mov、mkv 录像");
        }
        assertMediaMagic(file, ext);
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

    private void assertMediaMagic(MultipartFile file, String ext) {
        try (InputStream in = file.getInputStream()) {
            boolean expectsWebm = ".webm".equals(ext) || ".mkv".equals(ext);
            if (expectsWebm != ".webm".equals(detectVideoFormat(in))) {
                throw new BusinessException("录像内容与扩展名不符");
            }
        } catch (IOException e) {
            throw new BusinessException("无法读取录像文件");
        }
    }

    static String detectVideoFormat(InputStream in) throws IOException {
        byte[] head = in.readNBytes(8);
        if (head.length < 8) {
            throw new BusinessException("录像文件内容不完整");
        }
        if ((head[0] & 0xFF) == 0x1A && (head[1] & 0xFF) == 0x45
                && (head[2] & 0xFF) == 0xDF && (head[3] & 0xFF) == 0xA3) {
            return ".webm";
        }
        if (head[4] == 'f' && head[5] == 't' && head[6] == 'y' && head[7] == 'p') {
            return ".mp4";
        }
        throw new BusinessException("录像格式无效");
    }

    private String extension(String filename) {
        if (!StringUtils.hasText(filename) || !filename.contains(".")) {
            return "";
        }
        return filename.substring(filename.lastIndexOf('.')).toLowerCase(Locale.ROOT);
    }
}
