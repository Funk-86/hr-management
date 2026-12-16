package com.funk.hrmanagement.module.notification.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.funk.hrmanagement.common.dto.PageQuery;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.common.result.PageResult;
import com.funk.hrmanagement.common.util.SecurityUtil;
import com.funk.hrmanagement.module.auth.entity.User;
import com.funk.hrmanagement.module.auth.mapper.UserMapper;
import com.funk.hrmanagement.module.auth.service.UserSettingService;
import com.funk.hrmanagement.module.notification.constant.NotificationBizType;
import com.funk.hrmanagement.module.notification.entity.Notification;
import com.funk.hrmanagement.module.notification.mapper.NotificationMapper;
import com.funk.hrmanagement.module.notification.service.NotificationService;
import com.funk.hrmanagement.module.notification.sse.NotificationSseHub;
import com.funk.hrmanagement.module.notification.vo.NotificationVO;
import com.funk.hrmanagement.module.notification.vo.StreamTicketVO;
import com.funk.hrmanagement.module.notification.vo.UnreadPushVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private final NotificationMapper notificationMapper;
    private final UserMapper userMapper;
    private final NotificationSseHub notificationSseHub;
    private final UserSettingService userSettingService;

    @Override
    public void sendToUsers(Collection<Long> userIds, String title, String content,
                            String bizType, Long bizId, String link) {
        if (CollectionUtils.isEmpty(userIds) || !StringUtils.hasText(title) || !StringUtils.hasText(bizType)) {
            return;
        }
        Set<Long> uniqueIds = userIds.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (uniqueIds.isEmpty()) {
            return;
        }
        String resolvedLink = StringUtils.hasText(link) ? link : NotificationBizType.DEFAULT_TASK_LINK;
        Long senderId = null;
        try {
            senderId = SecurityUtil.getUserId();
        } catch (Exception ignored) {
            // 无登录上下文时仍可发送系统消息
        }
        for (Long userId : uniqueIds) {
            if (!userSettingService.allowsNotification(userId, bizType)) {
                log.debug("用户 {} 已关闭业务类型 {} 的消息提醒，跳过", userId, bizType);
                continue;
            }
            Notification n = new Notification();
            n.setUserId(userId);
            n.setTitle(title);
            n.setContent(content);
            n.setBizType(bizType);
            n.setBizId(bizId);
            n.setLink(resolvedLink);
            n.setIsRead(0);
            if (senderId != null) {
                n.setCreatedBy(senderId);
            }
            notificationMapper.insert(n);
            pushAfterCommit(userId, toVO(n));
        }
    }

    @Override
    public void sendToEmployees(Collection<Long> employeeIds, String title, String content,
                                String bizType, Long bizId, String link) {
        if (CollectionUtils.isEmpty(employeeIds)) {
            return;
        }
        Set<Long> empIds = employeeIds.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (empIds.isEmpty()) {
            return;
        }
        List<User> users = userMapper.selectList(
                new LambdaQueryWrapper<User>()
                        .in(User::getEmployeeId, empIds)
                        .eq(User::getStatus, 1));
        List<Long> userIds = users.stream().map(User::getId).filter(Objects::nonNull).toList();
        if (userIds.isEmpty()) {
            log.warn("站内消息跳过：员工 {} 均无关联登录账号", empIds);
            return;
        }
        Set<Long> foundEmpIds = users.stream()
                .map(User::getEmployeeId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        for (Long empId : empIds) {
            if (!foundEmpIds.contains(empId)) {
                log.warn("站内消息跳过：员工ID {} 未关联登录账号", empId);
            }
        }
        sendToUsers(userIds, title, content, bizType, bizId, link);
    }

    @Override
    public PageResult<NotificationVO> listMine(Boolean onlyUnread, PageQuery pageQuery) {
        Long userId = SecurityUtil.getUserId();
        int pageNum = pageQuery.getPageNum() == null ? 1 : pageQuery.getPageNum();
        int pageSize = pageQuery.getPageSize() == null ? 20 : pageQuery.getPageSize();

        LambdaQueryWrapper<Notification> wrapper = new LambdaQueryWrapper<Notification>()
                .eq(Notification::getUserId, userId)
                .eq(Boolean.TRUE.equals(onlyUnread), Notification::getIsRead, 0)
                .orderByDesc(Notification::getCreatedAt, Notification::getId);

        IPage<Notification> page = notificationMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        IPage<NotificationVO> voPage = page.convert(this::toVO);
        return PageResult.of(voPage);
    }

    @Override
    public long unreadCount() {
        Long userId = SecurityUtil.getUserId();
        Long count = notificationMapper.selectCount(
                new LambdaQueryWrapper<Notification>()
                        .eq(Notification::getUserId, userId)
                        .eq(Notification::getIsRead, 0));
        return count == null ? 0L : count;
    }

    @Override
    public void markRead(Long id) {
        if (id == null) {
            throw new BusinessException("消息ID不能为空");
        }
        Long userId = SecurityUtil.getUserId();
        Notification n = notificationMapper.selectById(id);
        if (n == null || !Objects.equals(n.getUserId(), userId)) {
            throw new BusinessException("消息不存在");
        }
        if (n.getIsRead() != null && n.getIsRead() == 1) {
            return;
        }
        notificationMapper.update(null, new LambdaUpdateWrapper<Notification>()
                .eq(Notification::getId, id)
                .eq(Notification::getUserId, userId)
                .set(Notification::getIsRead, 1));
        pushAfterCommit(userId, null);
    }

    @Override
    public void markAllRead() {
        Long userId = SecurityUtil.getUserId();
        notificationMapper.update(null, new LambdaUpdateWrapper<Notification>()
                .eq(Notification::getUserId, userId)
                .eq(Notification::getIsRead, 0)
                .set(Notification::getIsRead, 1));
        pushAfterCommit(userId, null);
    }

    @Override
    public StreamTicketVO createStreamTicket() {
        Long userId = SecurityUtil.getUserId();
        String ticket = notificationSseHub.createTicket(userId);
        StreamTicketVO vo = new StreamTicketVO();
        vo.setTicket(ticket);
        vo.setExpiresIn(notificationSseHub.ticketTtlSeconds());
        return vo;
    }

    @Override
    public SseEmitter subscribeStream(String ticket) {
        Long userId = notificationSseHub.consumeTicket(ticket);
        if (userId == null) {
            throw new BusinessException("SSE 连接 ticket 无效或已过期");
        }
        return notificationSseHub.subscribe(userId);
    }

    @Override
    public void resolveWorkflow(Long taskId) {
        List<Notification> pending = notificationMapper.selectList(new LambdaQueryWrapper<Notification>()
                .eq(Notification::getBizId, taskId).eq(Notification::getIsRead, 0)
                .in(Notification::getBizType, "WF_PENDING", "WF_REMINDER"));
        if (pending.isEmpty()) return;
        notificationMapper.update(null, new LambdaUpdateWrapper<Notification>()
                .in(Notification::getId, pending.stream().map(Notification::getId).toList())
                .set(Notification::getIsRead, 1));
        pending.stream().map(Notification::getUserId).distinct().forEach(id -> pushAfterCommit(id, null));
    }

    private void pushAfterCommit(Long userId, NotificationVO latest) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            pushUnread(userId, latest);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { pushUnread(userId, latest); }
        });
    }

    private void pushUnread(Long userId, NotificationVO latest) {
        try {
            Long count = notificationMapper.selectCount(
                    new LambdaQueryWrapper<Notification>()
                            .eq(Notification::getUserId, userId)
                            .eq(Notification::getIsRead, 0));
            UnreadPushVO push = new UnreadPushVO();
            push.setUnreadCount(count == null ? 0L : count);
            push.setLatest(latest);
            notificationSseHub.pushUnread(userId, push);
        } catch (Exception e) {
            log.warn("SSE 推送失败 userId={}", userId, e);
        }
    }

    private NotificationVO toVO(Notification n) {
        NotificationVO vo = new NotificationVO();
        vo.setId(n.getId());
        vo.setTitle(n.getTitle());
        vo.setContent(n.getContent());
        vo.setBizType(n.getBizType());
        vo.setBizId(n.getBizId());
        vo.setLink(n.getLink());
        vo.setIsRead(n.getIsRead());
        vo.setCreatedAt(n.getCreatedAt());
        return vo;
    }
}
