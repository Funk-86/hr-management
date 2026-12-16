package com.funk.hrmanagement.module.notification.service;

import com.funk.hrmanagement.common.dto.PageQuery;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.module.notification.vo.NotificationVO;
import com.funk.hrmanagement.module.notification.vo.StreamTicketVO;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Collection;

public interface NotificationService {

    void sendToUsers(Collection<Long> userIds, String title, String content,
                     String bizType, Long bizId, String link);

    void sendToEmployees(Collection<Long> employeeIds, String title, String content,
                         String bizType, Long bizId, String link);

    PageResult<NotificationVO> listMine(Boolean onlyUnread, PageQuery pageQuery);

    long unreadCount();

    void resolveWorkflow(Long taskId);

    void markRead(Long id);

    void markAllRead();

    /** 建立 SSE 连接（需有效 ticket） */
    SseEmitter subscribeStream(String ticket);

    /** 为当前登录用户签发 SSE 连接 ticket */
    StreamTicketVO createStreamTicket();
}
