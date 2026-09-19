package org.example.hrmanagement.module.recruit.service;

import org.apache.tika.Tika;
import org.example.hrmanagement.common.exception.BusinessException;
import org.example.hrmanagement.module.recruit.constant.DocumentKeywords;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 简历上传校验、Tika 文本抽取与「像不像简历」关键词校验（移植自 ai_meeting FileService）。
 */
@Component
public class ResumeTextExtractor {

    private static final long MAX_FILE_BYTES = 2L * 1024 * 1024;
    private static final int MIN_TEXT_LENGTH = 80;
    private static final int MAX_PARSE_CHARS = 200_000;

    private static final Set<String> ALLOWED_EXT = Set.of(".pdf", ".docx", ".txt", ".md");
    private static final Set<String> ALLOWED_MIME = Set.of(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "text/plain",
            "text/markdown",
            "application/octet-stream"
    );

    /**
     * 从上传文件抽取规范化文本；无文件返回空串（不抛错）。
     */
    public String extract(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return "";
        }
        validateFile(file);
        try (InputStream in = file.getInputStream()) {
            return parseAndNormalize(in);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("无法从文件中提取有效文本");
        }
    }

    public void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("上传文件为空");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new BusinessException("单个文件不能超过 2MB");
        }
        String originalName = file.getOriginalFilename();
        if (originalName == null || originalName.isBlank()) {
            throw new BusinessException("文件名无效");
        }
        String lower = originalName.toLowerCase(Locale.ROOT);
        boolean extOk = ALLOWED_EXT.stream().anyMatch(lower::endsWith);
        if (!extOk) {
            throw new BusinessException("仅支持 PDF、Word（.docx）、TXT、Markdown");
        }
        String contentType = file.getContentType();
        if (contentType != null && !contentType.isBlank()
                && !ALLOWED_MIME.contains(contentType.toLowerCase(Locale.ROOT))) {
            throw new BusinessException("文件类型不被支持");
        }
    }

    public void validateResumeContent(String text) {
        validateDocumentContent("resume", text);
    }

    public void validateJdContent(String text) {
        validateDocumentContent("jd", text);
    }

    public void validateDocumentContent(String kind, String text) {
        if (!StringUtils.hasText(text)) {
            throw new BusinessException("无法提取文字内容");
        }
        List<String> keyWords;
        String label;
        if ("resume".equals(kind)) {
            keyWords = DocumentKeywords.RESUME;
            label = "简历";
        } else if ("jd".equals(kind)) {
            keyWords = DocumentKeywords.JD;
            label = "职位描述";
        } else {
            throw new BusinessException("种类参数无效");
        }
        String haystack = text.toLowerCase(Locale.ROOT);
        long hit = keyWords.stream()
                .map(k -> k.toLowerCase(Locale.ROOT))
                .filter(haystack::contains)
                .count();
        if (hit < DocumentKeywords.MIN_HIT_COUNT) {
            throw new BusinessException("内容不太像" + label + "，请确认文件或粘贴文本");
        }
    }

    private String parseAndNormalize(InputStream in) {
        try {
            Tika tika = new Tika();
            tika.setMaxStringLength(MAX_PARSE_CHARS);
            String raw = tika.parseToString(in);
            if (raw == null) {
                throw new BusinessException("无法从文件中提取有效文本");
            }
            String normalized = raw.replaceAll("\\s+", " ").trim();
            if (normalized.length() < MIN_TEXT_LENGTH) {
                throw new BusinessException("无法从文件中提取有效文本");
            }
            return normalized;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("无法从文件中提取有效文本");
        }
    }
}
