package com.funk.hrmanagement.module.ai.service;

import com.funk.hrmanagement.module.ai.dto.AiChatRequest;
import com.funk.hrmanagement.module.ai.dto.AiTaskDraftRequest;
import com.funk.hrmanagement.module.ai.vo.AiChatVO;
import com.funk.hrmanagement.module.ai.vo.AiTaskDraftVO;

public interface AiService {

    AiChatVO chat(AiChatRequest request);

    AiTaskDraftVO taskDraft(AiTaskDraftRequest request);
}
