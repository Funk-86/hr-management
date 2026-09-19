package org.example.hrmanagement.module.checklist.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.result.Result;
import org.example.hrmanagement.module.checklist.entity.ChecklistInstance;
import org.example.hrmanagement.module.checklist.entity.ChecklistTemplate;
import org.example.hrmanagement.module.checklist.service.ChecklistService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Tag(name = "入离职清单")
@RestController
@RequestMapping("/checklists")
@RequiredArgsConstructor
public class ChecklistController {
    private final ChecklistService checklistService;

    @GetMapping("/templates")
    @PreAuthorize("isAuthenticated()")
    public Result<List<ChecklistTemplate>> templates(@RequestParam(required = false) String scene) {
        return Result.success(checklistService.listTemplates(scene));
    }

    @GetMapping("/instances")
    @PreAuthorize("isAuthenticated()")
    public Result<List<ChecklistInstance>> instances(
            @RequestParam Long employeeId, @RequestParam(required = false) String scene) {
        return Result.success(checklistService.listInstances(employeeId, scene));
    }

    @PostMapping("/start")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','HR_ADMIN','HR_SSC','HR_ER')")
    public Result<Void> start(@RequestBody Map<String, Object> body) {
        Long employeeId = Long.valueOf(String.valueOf(body.get("employeeId")));
        String scene = String.valueOf(body.get("scene"));
        checklistService.startForEmployee(employeeId, scene, null, null);
        return Result.success();
    }

    @PostMapping("/instances/{id}/complete")
    @PreAuthorize("isAuthenticated()")
    public Result<Void> complete(@PathVariable Long id) {
        checklistService.completeItem(id);
        return Result.success();
    }
}
