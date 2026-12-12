package com.bugscope.service;

import com.bugscope.model.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Dashboard istatistikleri (dokuman 5. bolum).
 * Sayilar kullanicinin GOREBILDIGI hatalardan hesaplanir; bu yuzden dashboard rol bazlidir:
 * ADMIN tum sistemi, DEVELOPER kendi projelerini, TESTER kendi raporlarini gorur.
 */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final Set<BugStatus> ACTIVE =
            EnumSet.of(BugStatus.OPEN, BugStatus.ASSIGNED, BugStatus.IN_PROGRESS, BugStatus.REOPENED);
    private static final Set<BugStatus> DONE_BY_DEVELOPER =
            EnumSet.of(BugStatus.RESOLVED, BugStatus.VERIFIED, BugStatus.CLOSED);

    private final BugService bugService;

    public record DeveloperStat(String username, long assigned, long resolved) {
        public int rate() {
            return assigned == 0 ? 0 : (int) Math.round(100.0 * resolved / assigned);
        }
    }

    public record Stats(long total, long open, long waitingVerification, long verified, long critical,
                        Map<Severity, Long> bySeverity, Map<BugStatus, Long> byStatus,
                        Map<String, Long> byProject, List<DeveloperStat> developers, List<Bug> recent) {

        /** Cubuk grafiklerde yuzde genislik icin. */
        public int percent(long value) {
            return total == 0 ? 0 : (int) Math.round(100.0 * value / total);
        }
    }

    public Stats build(User actor) {
        List<Bug> bugs = bugService.findVisibleBugs(actor);

        Map<Severity, Long> bySeverity = new EnumMap<>(Severity.class);
        for (Severity s : Severity.values()) {
            bySeverity.put(s, bugs.stream().filter(b -> b.getSeverity() == s).count());
        }
        Map<BugStatus, Long> byStatus = new EnumMap<>(BugStatus.class);
        for (BugStatus s : BugStatus.values()) {
            byStatus.put(s, bugs.stream().filter(b -> b.getStatus() == s).count());
        }
        Map<String, Long> byProject = new TreeMap<>();
        bugs.forEach(b -> byProject.merge(b.getProject().getName(), 1L, Long::sum));

        // Developer performansi: kendisine atanan hatalarin kacini cozmus
        Map<String, long[]> dev = new TreeMap<>();
        for (Bug b : bugs) {
            if (b.getAssignee() == null) {
                continue;
            }
            long[] counts = dev.computeIfAbsent(b.getAssignee().getUsername(), k -> new long[2]);
            counts[0]++;
            if (DONE_BY_DEVELOPER.contains(b.getStatus())) {
                counts[1]++;
            }
        }
        List<DeveloperStat> developers = dev.entrySet().stream()
                .map(e -> new DeveloperStat(e.getKey(), e.getValue()[0], e.getValue()[1]))
                .toList();

        return new Stats(
                bugs.size(),
                bugs.stream().filter(b -> ACTIVE.contains(b.getStatus())).count(),
                byStatus.get(BugStatus.RESOLVED),
                byStatus.get(BugStatus.VERIFIED) + byStatus.get(BugStatus.CLOSED),
                bugs.stream().filter(b -> b.getSeverity() == Severity.CRITICAL && ACTIVE.contains(b.getStatus())).count(),
                bySeverity, byStatus, byProject, developers,
                bugs.stream().limit(8).toList());
    }
}
