package com.funk.hrmanagement.module.interview;

import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.module.interview.livekit.InterviewMediaStorage;
import com.funk.hrmanagement.module.interview.livekit.LiveKitProperties;
import com.funk.hrmanagement.module.interview.livekit.RecordingParts;
import com.funk.hrmanagement.module.recruit.config.RecruitProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RecordingStorageTest {
    @TempDir Path root;
    RecordingParts parts;
    InterviewMediaStorage storage;
    UUID upload = UUID.randomUUID();

    @BeforeEach
    void init() {
        var options = new LiveKitProperties();
        options.setRecordingDir(root.toString());
        storage = new InterviewMediaStorage(options, new RecruitProperties());
        parts = new RecordingParts(storage);
    }

    @Test
    void largeRecordingSurvivesRetriesAndLostAcknowledgements() throws Exception {
        byte[] block = new byte[2 * 1024 * 1024];
        block[0] = 0x1a;
        block[1] = 0x45;
        block[2] = (byte) 0xdf;
        block[3] = (byte) 0xa3;
        var chunk = new MockMultipartFile("file", block);
        long size = 26L * block.length;
        for (int i = 0; i < 26; i++) {
            long offset = (long) i * block.length;
            assertThat(parts.append(1L, upload, offset, chunk)).isEqualTo(offset + block.length);
            assertThat(parts.append(1L, upload, offset, chunk)).isEqualTo(offset + block.length);
        }
        assertThatThrownBy(() -> parts.publish(1L, upload, size + 1)).isInstanceOf(BusinessException.class);
        assertThat(parts.started(1L, upload)).isTrue();
        var recording = parts.publish(1L, upload, size);
        assertThat(recording).endsWith(".webm");
        assertThat(Files.size(storage.resolveRecording(recording))).isEqualTo(size);
        assertThat(parts.started(1L, upload)).isFalse();
    }

    @Test
    void cannotSkipOffsetsOverwriteBytesOrPublishInvalidContent() {
        var chunk = new MockMultipartFile("file", new byte[10]);
        assertThatThrownBy(() -> parts.append(1L, upload, 1, chunk)).isInstanceOf(BusinessException.class);
        parts.append(1L, upload, 0, chunk);
        assertThatThrownBy(() -> parts.append(1L, upload, 0, new MockMultipartFile("file", new byte[]{1})))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> parts.append(1L, upload, 11, chunk)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> parts.append(1L, upload, 10, new MockMultipartFile("file", new byte[0])))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> parts.publish(1L, upload, 10)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> parts.publish(2L, upload, 10)).isInstanceOf(BusinessException.class);
    }
}
