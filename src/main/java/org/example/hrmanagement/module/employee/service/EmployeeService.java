package org.example.hrmanagement.module.employee.service;

import org.example.hrmanagement.common.dto.PageQuery;
import org.example.hrmanagement.common.result.PageResult;
import org.example.hrmanagement.module.employee.dto.EmployeeCreateDTO;
import org.example.hrmanagement.module.employee.dto.EmployeeUpdateDTO;
import org.example.hrmanagement.module.employee.vo.EmployeeImportResultVO;
import org.example.hrmanagement.module.employee.vo.EmployeeVO;
import org.springframework.web.multipart.MultipartFile;

import jakarta.servlet.http.HttpServletResponse;
import java.util.List;

public interface EmployeeService {
    PageResult<EmployeeVO> list(PageQuery page, Long deptId, Integer status, String keyword, String roleCode);

    /** 导出用列表（复用数据权限与筛选，最多 5000 条） */
    List<EmployeeVO> listForExport(Long deptId, Integer status, String keyword, String roleCode);

    EmployeeVO findById(Long id);
    void insert(EmployeeCreateDTO dto);
    void update(Long id, EmployeeUpdateDTO dto);
    void delete(Long id);

    /** 下载员工导入模板 */
    void writeImportTemplate(HttpServletResponse response);

    /** Excel 批量导入员工（仅新增） */
    EmployeeImportResultVO importEmployees(MultipartFile file);

    /**
     * 系统内部：按角色编码替换员工角色。
     * 不校验操作者是否为 HR；若账号含 SUPER_ADMIN 则跳过。
     */
    void replaceAssignableRole(Long employeeId, String roleCode);
}
