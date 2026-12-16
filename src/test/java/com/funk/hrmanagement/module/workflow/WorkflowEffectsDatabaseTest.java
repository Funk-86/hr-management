package com.funk.hrmanagement.module.workflow;

import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.config.HrDatabaseTest;
import com.funk.hrmanagement.module.workflow.service.WorkflowEffects;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@HrDatabaseTest
class WorkflowEffectsDatabaseTest {
    @Autowired JdbcTemplate db;
    @Autowired WorkflowEffects effects;

    @Test
    void failedRecordRollsBackAndDoesNotBlockOtherRecordsOrRepeatSuccesses() {
        String type = "TEST_" + UUID.randomUUID().toString().substring(0, 12);
        try {
            db.update("""
                    INSERT INTO wf_task (biz_type,biz_id,node_seq,node_code,status,effect_state)
                    VALUES (?,1,2,'HR',1,'WAITING'), (?,2,2,'HR',1,'WAITING')
                    """, type, type);
            String apply = """
                    UPDATE wf_task SET remark='changed',effect_state='APPLIED',effect_note=NULL
                    WHERE biz_type=? AND biz_id=?
                    """;
            int count = effects.execute(type, List.of(1L, 2L), id -> {
                db.update(apply, type, id);
                if (id == 1L) throw new BusinessException("目标岗位已停用");
            });
            assertThat(count).isOne();
            assertThat(db.queryForObject("""
                    SELECT COUNT(*) FROM wf_task WHERE biz_type=? AND biz_id=1 AND effect_state='FAILED'
                       AND effect_note='目标岗位已停用' AND remark IS NULL
                    """, Integer.class, type)).isOne();
            assertThat(db.queryForObject("SELECT effect_state FROM wf_task WHERE biz_type=? AND biz_id=2",
                    String.class, type)).isEqualTo("APPLIED");
            int retry = effects.execute(type, List.of(1L, 2L), id -> {
                assertThat(id).isEqualTo(1L);
                db.update(apply, type, id);
            });
            assertThat(retry).isOne();
            assertThat(db.queryForObject("SELECT COUNT(*) FROM wf_task WHERE biz_type=? AND effect_state='APPLIED'",
                    Integer.class, type)).isEqualTo(2);
        } finally {
            db.update("DELETE FROM wf_task WHERE biz_type=?", type);
        }
    }
}
