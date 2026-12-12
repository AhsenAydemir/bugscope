package com.bugscope.service;

import com.bugscope.model.BugStatus;
import com.bugscope.model.Severity;

/** Hata listesindeki filtreler. Bos (null) olan alan filtrelenmez. */
public record BugFilter(Long projectId, BugStatus status, Severity severity, String query) {

    public static BugFilter none() {
        return new BugFilter(null, null, null, null);
    }
}
