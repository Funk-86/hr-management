package com.funk.hrmanagement.module.document.service;

import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.module.document.dto.ContractExpireQueryDTO;
import com.funk.hrmanagement.module.document.dto.DocumentQueryDTO;
import com.funk.hrmanagement.module.document.vo.ContractExpireVO;
import com.funk.hrmanagement.module.document.vo.DocumentFilePayload;
import com.funk.hrmanagement.module.document.vo.EmployeeDocumentVO;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

public interface EmployeeDocumentService {

    PageResult<EmployeeDocumentVO> page(DocumentQueryDTO query);

    PageResult<ContractExpireVO> pageContractExpire(ContractExpireQueryDTO query);

    void extendExpire(Long id, LocalDate expireDate, String remark);

    EmployeeDocumentVO upload(
            Long employeeId,
            Integer docType,
            String title,
            LocalDate effectiveDate,
            LocalDate expireDate,
            String remark,
            MultipartFile file);

    void delete(Long id);

    /** 按权限读取文件流，供预览/下载 */
    DocumentFilePayload openFile(Long id);
}
