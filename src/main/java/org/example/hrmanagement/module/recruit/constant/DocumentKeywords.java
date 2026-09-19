package org.example.hrmanagement.module.recruit.constant;

import java.util.List;

/**
 * 文档内容轻量校验关键词（移植自 ai_meeting）。
 */
public final class DocumentKeywords {

    private DocumentKeywords() {
    }

    /** 至少命中几个关键词才视为像该类型 */
    public static final int MIN_HIT_COUNT = 2;

    public static final List<String> RESUME = List.of(
            "简历",
            "个人信息",
            "教育",
            "学历",
            "经历",
            "工作经历",
            "实习",
            "项目",
            "项目经历",
            "技能",
            "专业技能",
            "自我评价",
            "求职意向",
            "本科",
            "硕士",
            "邮箱",
            "电话",
            "手机"
    );

    public static final List<String> JD = List.of(
            "职位",
            "岗位",
            "职责",
            "岗位职责",
            "要求",
            "任职要求",
            "任职",
            "学历",
            "经验",
            "加分项",
            "福利",
            "招聘",
            "Job Description",
            "Responsibilities",
            "Requirements",
            "Qualifications"
    );
}
