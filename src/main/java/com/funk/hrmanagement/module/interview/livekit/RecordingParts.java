package com.funk.hrmanagement.module.interview.livekit;

import com.funk.hrmanagement.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;

/** Session writes are serialized by a row lock in InterviewServiceImpl. */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecordingParts {
    private static final int MAX_PART_BYTES = 4 * 1024 * 1024;
    private static final long MAX_VIDEO_BYTES = 2L * 1024 * 1024 * 1024;
    private final InterviewMediaStorage storage;

    private Path staging(Long sessionId, UUID upload) {
        return storage.resolveRecording("session-" + sessionId + "/upload-" + upload + ".part");
    }

    public boolean started(Long sessionId, UUID upload) {
        return Files.isRegularFile(staging(sessionId, upload));
    }

    public long append(Long sessionId, UUID upload, long offset, MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_PART_BYTES
                || offset < 0 || offset > MAX_VIDEO_BYTES - file.getSize()) {
            throw new BusinessException("录像分片为空或超出限制（每片 4 MB，单段 2 GB）");
        }
        Path path = staging(sessionId, upload);
        if (offset != 0 && !Files.isRegularFile(path)) {
            throw new BusinessException("录像分片未找到，请检查上次上传结果");
        }
        try {
            byte[] bytes = file.getBytes();
            Files.createDirectories(path.getParent());
            try (var target = new RandomAccessFile(path.toFile(), "rw")) {
                long written = target.length();
                if (offset > written) {
                    throw new BusinessException("录像分片不连续，请重新提交前一片");
                }
                // A timeout can occur after some or all bytes reached disk. Verify the overlap.
                int overlap = (int) Math.min(written - offset, bytes.length);
                target.seek(offset);
                if (overlap > 0) {
                    byte[] previous = new byte[overlap];
                    target.readFully(previous);
                    if (!Arrays.equals(previous, 0, overlap, bytes, 0, overlap)) {
                        throw new BusinessException("录像分片与已上传内容不一致");
                    }
                }
                if (overlap < bytes.length) {
                    target.write(bytes, overlap, bytes.length - overlap);
                    target.getFD().sync();
                }
                return offset + bytes.length;
            }
        } catch (IOException e) {
            log.warn("写入面试录像分片失败，session={}", sessionId, e);
            throw new BusinessException("录像分片写入失败，请重试");
        }
    }

    public String publish(Long sessionId, UUID upload, long totalBytes) {
        Path partial = staging(sessionId, upload);
        try {
            if (totalBytes <= 0 || !Files.isRegularFile(partial) || Files.size(partial) != totalBytes) {
                throw new BusinessException("录像尚未传完，无法确认保存");
            }
            String format;
            try (var in = Files.newInputStream(partial)) {
                format = InterviewMediaStorage.detectVideoFormat(in);
            }
            String relative = "session-" + sessionId + "/" + upload + format;
            Path target = storage.resolveRecording(relative);
            Files.move(partial, target);
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status == STATUS_ROLLED_BACK) {
                            try {
                                Files.move(target, partial);
                            } catch (IOException e) {
                                log.error("恢复待提交的面试录像失败，session={}", sessionId, e);
                            }
                        }
                    }
                });
            }
            return relative;
        } catch (IOException e) {
            log.warn("完成面试录像失败，session={}", sessionId, e);
            throw new BusinessException("录像保存失败，请重试");
        }
    }

    /** Never delete a published file. Abandoned staging files expire after two days. */
    @Scheduled(cron = "0 25 3 * * ?")
    public void expireAbandonedUploads() throws IOException {
        Path root = storage.resolveRecording("");
        if (!Files.isDirectory(root)) {
            return;
        }
        Instant cutoff = Instant.now().minus(Duration.ofDays(2));
        try (var files = Files.find(root, 2, (path, attrs) -> attrs.isRegularFile()
                && path.getFileName().toString().matches("upload-[0-9a-f-]{36}[.]part")
                && attrs.lastModifiedTime().toInstant().isBefore(cutoff))) {
            for (Path path : files.toList()) {
                Files.deleteIfExists(path);
            }
        }
    }
}
