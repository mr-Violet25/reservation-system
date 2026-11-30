package com.sergis.resort.service;

import com.sergis.resort.model.AuditEntry;

import java.util.List;

/**
 * One page of the audit trail, newest first.
 *
 * @param total number of entries matching the filters, across all pages
 */
public record AuditPage(
        List<AuditEntry> entries,
        int total,
        int pageIndex,
        int pageSize) {

    public int pageCount() {
        return Math.max(1, (total + pageSize - 1) / pageSize);
    }
}
