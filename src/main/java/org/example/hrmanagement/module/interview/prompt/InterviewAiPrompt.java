package org.example.hrmanagement.module.interview.prompt;

import org.example.hrmanagement.module.interview.deepseek.ChatMessage;
import org.example.hrmanagement.module.interview.entity.InterviewMessage;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Component
public class InterviewAiPrompt {

    public interface HistoryItem {
        String getRole();
        String getContent();
    }

    private String difficultyLabel(String difficulty) {
        return switch (difficulty == null ? "" : difficulty) {
            case "junior" -> "初级（考察基础概念与正确用法，题面宜具体、可一句话说清）";
            case "mid" -> "中级（考察原理、对比与实践取舍）";
            case "senior" -> "高级（考察设计、权衡、复杂场景与领导力表达）";
            default -> difficulty == null ? "中级" : difficulty;
        };
    }

    private String materialOrNone(String text) {
        return StringUtils.hasText(text) ? text : "无";
    }

    private String buildSystemContent(String difficulty, String positionName, String resumeText, String jdText) {
        return """
            你是严谨的中文技术面试官。
            岗位：%s
            难度：%s
            要求：
            1. 每次回复简洁，以提问为主；可根据上一答追问；
            2. 不要一次性抛出所有问题；
            3. 不要泄露评分标准；
            4. 全程使用中文（专有名词可保留英文）；
            5. 每场面试的第一问必须是你当场新拟的，不要背模板题；不同场次必须换题。
            6. 若下方提供了候选人材料（非「无」），出题须结合材料，不要无视。

            【候选人简历】
            %s

            【目标职位描述】
            %s
            """.formatted(
                positionName,
                difficultyLabel(difficulty),
                materialOrNone(resumeText),
                materialOrNone(jdText)
        );
    }

    public List<ChatMessage> getOpeningMessages(String difficulty, String positionName,
                                                 String resumeText, String jdText) {
        String salt = UUID.randomUUID().toString().substring(0, 8);
        String user = """
            请寒暄一句，请候选人做自我介绍，然后给出本场的第一个技术问题。
            本场会话盐：%s（仅用于保证本场题面与其他场次不同，不要向候选人朗读该盐）。
            硬性约束：
            1. 第一题必须由你现场原创，贴合岗位「%s」与当前难度，不要从常见八股清单里原样照搬；
            2. 禁止开场就问以下烂题（或等价改写）：
               - == 与 equals 的区别
               - String / StringBuilder / StringBuffer 的区别
               - HashMap 底层原理（初级尤其禁止）
               - 什么是多态 / 封装 / 继承（空泛背诵）
               - 进程与线程的区别（空泛背诵）
            3. 只出一题；可以是小场景、纠错、对比选择或结合日常开发的具体问法；
            4. 不要解释你为何选题，直接问。
            """.formatted(salt, positionName);
        return List.of(
                new ChatMessage("system", buildSystemContent(difficulty, positionName, resumeText, jdText)),
                new ChatMessage("user", user)
        );
    }

    public List<ChatMessage> buildFollowUpMessages(String difficulty, String positionName,
                                                    String resumeText, String jdText,
                                                    List<InterviewMessage> history,
                                                    boolean lastRound) {
        List<ChatMessage> messages = new ArrayList<>();
        String system = buildSystemContent(difficulty, positionName, resumeText, jdText);
        if (lastRound) {
            system = system + """
                    重要：本轮是最后一轮回答。
                    请简短回应对方刚才的内容（一两句即可），不要再提出任何新的面试问题，
                    并明确告知面试问答环节已结束，请候选人点击「结束面试」生成评价报告。
                    """;
        }
        messages.add(new ChatMessage("system", system));
        if (history != null) {
            for (InterviewMessage item : history) {
                if (!"user".equals(item.getRole()) && !"assistant".equals(item.getRole())) {
                    continue;
                }
                messages.add(new ChatMessage(item.getRole(), item.getContent()));
            }
        }
        return messages;
    }

    public List<ChatMessage> getReportMessages(String difficulty, String positionName,
                                                String resumeText, String jdText,
                                                String dialogueText) {
        String system = """
            你是严谨的中文技术面试评价官。
            岗位：%s
            难度：%s

            请根据完整面试对话，给出结构化评价。
            要求：
            1. 只输出一个 JSON 对象，不要 Markdown，不要代码围栏，不要任何多余说明文字；
            2. 全程中文（专有名词可保留英文）；
            3. 分数均为 0–100 的整数；若对话样本不足（例如只有开场几乎无回答），总分与各维可偏低，并在 weaknesses/suggestions 中说明样本不足；
            4. strengths、weaknesses、suggestions 各给 2–5 条短句；highlights 选 1–3 个关键问答点评，样本不足时可给空数组；
            5. 若下方提供了候选人材料，可在 fit 维度与优缺点中参考与岗位的匹配度；
            6. JSON 字段与类型必须严格如下（不要增删字段名）：
            {
              "totalScore": 0,
              "dimensions": {
                "clarity": 0,
                "depth": 0,
                "structure": 0,
                "fit": 0
              },
              "strengths": ["", ""],
              "weaknesses": ["", ""],
              "suggestions": ["", ""],
              "highlights": [
                {
                  "question": "",
                  "answerSummary": "",
                  "comment": ""
                }
              ]
            }

            【候选人简历】
            %s

            【目标职位描述】
            %s
            """.formatted(
                positionName,
                difficultyLabel(difficulty),
                materialOrNone(resumeText),
                materialOrNone(jdText)
        );
        return List.of(
                new ChatMessage("system", system),
                new ChatMessage("user", "以下是完整面试对话，请按要求输出评价 JSON：\n" + dialogueText)
        );
    }
}
