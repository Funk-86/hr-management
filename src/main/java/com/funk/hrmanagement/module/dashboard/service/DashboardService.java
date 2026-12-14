package com.funk.hrmanagement.module.dashboard.service;

import com.funk.hrmanagement.module.dashboard.dto.DashboardDTO;
import com.funk.hrmanagement.module.dashboard.vo.DashboardVO;
import com.funk.hrmanagement.module.dashboard.vo.HrStatsVO;

public interface DashboardService {
    DashboardVO getDashboard(DashboardDTO dto);

    /** HR 统计看板 */
    HrStatsVO getHrStats(String yearMonth);
}
