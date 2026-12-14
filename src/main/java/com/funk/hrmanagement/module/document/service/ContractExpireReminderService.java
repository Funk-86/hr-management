package com.funk.hrmanagement.module.document.service;

public interface ContractExpireReminderService {
    /** @return 新发送的站内通知条数 */
    int runReminder();
}