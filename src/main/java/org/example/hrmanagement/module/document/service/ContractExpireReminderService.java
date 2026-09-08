package org.example.hrmanagement.module.document.service;

public interface ContractExpireReminderService {
    /** @return newly sent in-app notification count */
    int runReminder();
}