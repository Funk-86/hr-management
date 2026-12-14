package com.funk.hrmanagement.module.recruit.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import com.funk.hrmanagement.common.annotation.RateLimit;
import com.funk.hrmanagement.common.result.Result;
import com.funk.hrmanagement.module.recruit.dto.CandidateRegisterDTO;
import com.funk.hrmanagement.module.recruit.service.RecruitService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "求职者注册")
@RestController
@RequestMapping("/auth/candidate")
@RequiredArgsConstructor
public class CandidateRegisterController {

    private final RecruitService recruitService;

    @RateLimit(value = 5, time = 60)
    @PostMapping("/register")
    public Result<Map<String, Object>> register(@Valid @RequestBody CandidateRegisterDTO dto) {
        return Result.success(recruitService.registerCandidate(dto));
    }
}
