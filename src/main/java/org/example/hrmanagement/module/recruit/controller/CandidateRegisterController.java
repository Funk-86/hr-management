package org.example.hrmanagement.module.recruit.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.result.Result;
import org.example.hrmanagement.module.recruit.dto.CandidateRegisterDTO;
import org.example.hrmanagement.module.recruit.service.RecruitService;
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

    @PostMapping("/register")
    public Result<Map<String, Object>> register(@Valid @RequestBody CandidateRegisterDTO dto) {
        return Result.success(recruitService.registerCandidate(dto));
    }
}
