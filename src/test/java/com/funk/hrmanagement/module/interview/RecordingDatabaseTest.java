package com.funk.hrmanagement.module.interview;

import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.security.LoginUser;
import com.funk.hrmanagement.config.HrDatabaseTest;
import com.funk.hrmanagement.module.interview.controller.InterviewController;
import com.funk.hrmanagement.module.interview.service.InterviewService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@HrDatabaseTest
class RecordingDatabaseTest {
    @Autowired InterviewService interviews;
    @Autowired JdbcTemplate db;
    @Autowired TransactionTemplate transactions;

    private final UUID upload = UUID.randomUUID();
    private final MockMultipartFile header = new MockMultipartFile("file",
            new byte[]{0, 0, 0, 16, 'f', 't', 'y', 'p'});

    @BeforeEach
    void login() {
        var candidate = new LoginUser(27L, "candidate");
        candidate.setRoles(List.of("CANDIDATE"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(candidate, null, candidate.getAuthorities()));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    private void createSession(long id) {
        db.update("INSERT INTO hr_job_application(id, job_post_id, candidate_user_id) VALUES (?, 1, 27)", id);
        db.update("INSERT INTO hr_interview_session(id, application_id, status) VALUES (?, ?, 'IN_PROGRESS')", id, id);
    }

    @Test
    void multipartAndConfirmationAreIdempotentAndPlayable() throws Exception {
        createSession(71);
        var mvc = MockMvcBuilders.standaloneSetup(new InterviewController(interviews)).build();
        String base = "/interviews/71/recording/" + upload;
        for (int repeat = 0; repeat < 2; repeat++) {
            mvc.perform(multipart(base + "/parts").file(header).param("offset", "0"))
                    .andExpect(jsonPath("$.data").value(8));
        }
        for (int repeat = 0; repeat < 2; repeat++) {
            mvc.perform(post(base + "/finish").param("totalBytes", "8").param("durationSec", "2"))
                    .andExpect(jsonPath("$.data.contentType").value("video/mp4"));
        }
        var saved = interviews.listRecordings(71L);
        assertThat(saved).hasSize(1);
        assertThat(interviews.loadRecordingFile(71L, saved.get(0).getId()).getContentAsByteArray())
                .containsExactly(header.getBytes());
    }

    @Test
    void onlyStartedUploadsCanFinishAfterObserverEndsInterview() {
        createSession(72);
        interviews.uploadPart(72L, upload, 0, header);
        db.update("UPDATE hr_interview_session SET status='COMPLETED', ended_at=NOW() WHERE id=72");
        assertThatThrownBy(() -> interviews.uploadPart(72L, UUID.randomUUID(), 0, header))
                .isInstanceOf(BusinessException.class);
        interviews.uploadPart(72L, upload, 8, header);
        assertThat(interviews.finishUpload(72L, upload, 16, 2).getId()).isNotNull();
    }

    @Test
    void databaseRollbackLeavesTheRecordingAvailableForRetry() {
        createSession(73);
        interviews.uploadPart(73L, upload, 0, header);
        transactions.executeWithoutResult(tx -> {
            interviews.finishUpload(73L, upload, 8, 1);
            tx.setRollbackOnly();
        });
        assertThat(interviews.listRecordings(73L)).isEmpty();
        assertThat(interviews.finishUpload(73L, upload, 8, 1).getId()).isNotNull();
    }
}
