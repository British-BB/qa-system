package com.campus.qa.service;

import com.campus.qa.common.AuditAction;
import com.campus.qa.common.AuditModule;
import com.campus.qa.entity.SysAuditLog;
import com.campus.qa.mapper.SysAuditLogMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Writes one sys_audit_log row per state change with before/after JSON snapshots. The insert
 * joins the caller's transaction, so a failed audit write rolls the change back too.
 */
@Service
@RequiredArgsConstructor
public class AuditService {

    private final SysAuditLogMapper auditLogMapper;
    private final ObjectMapper objectMapper;

    public void log(Long userId, AuditModule module, AuditAction action, Long targetId,
                    Object before, Object after) {
        SysAuditLog entry = new SysAuditLog();
        entry.setUserId(userId);
        entry.setModule(module.name());
        entry.setAction(action.name());
        entry.setTargetId(targetId);
        entry.setBeforeJson(toJson(before));
        entry.setAfterJson(toJson(after));
        auditLogMapper.insert(entry);
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("Could not serialise audit snapshot", e);
        }
    }
}
