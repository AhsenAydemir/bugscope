package com.bugscope.service;

import com.bugscope.model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * DashboardService unit testleri: istatistikler kullanicinin gorebildigi hatalardan
 * dogru hesaplaniyor mu? (BugService sahte; gorunurluk kurallari BugServiceTest'te.)
 */
@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock
    private BugService bugService;

    private DashboardService dashboardService;

    private User admin;
    private User tester;
    private User developer;
    private Project projectA;
    private Project projectB;

    @BeforeEach
    void setUp() {
        dashboardService = new DashboardService(bugService);
        admin = TestData.user(1, Role.ADMIN);
        developer = TestData.user(2, Role.DEVELOPER);
        tester = TestData.user(4, Role.TESTER);
        projectA = TestData.project(1, developer, tester);
        projectB = TestData.project(2, developer, tester);
    }

    private Bug bug(long id, Project p, BugStatus status, Severity severity, User assignee) {
        Bug b = TestData.bug(id, p, tester, status);
        b.setSeverity(severity);
        b.setAssignee(assignee);
        return b;
    }

    @Test
    @DisplayName("Toplam, acik, dogrulama bekleyen, dogrulanmis ve kritik sayilari dogru hesaplanir")
    void countsAreCorrect() {
        List<Bug> bugs = List.of(
                bug(1, projectA, BugStatus.OPEN, Severity.CRITICAL, null),       // acik + kritik
                bug(2, projectA, BugStatus.IN_PROGRESS, Severity.HIGH, developer), // acik
                bug(3, projectA, BugStatus.RESOLVED, Severity.CRITICAL, developer), // dogrulama bekliyor (kritik ama aktif degil)
                bug(4, projectB, BugStatus.VERIFIED, Severity.LOW, developer),    // dogrulanmis
                bug(5, projectB, BugStatus.CLOSED, Severity.MEDIUM, developer),   // dogrulanmis
                bug(6, projectB, BugStatus.REJECTED, Severity.LOW, null));        // hicbiri
        when(bugService.findVisibleBugs(admin)).thenReturn(bugs);

        DashboardService.Stats stats = dashboardService.build(admin);

        assertThat(stats.total()).isEqualTo(6);
        assertThat(stats.open()).isEqualTo(2);
        assertThat(stats.waitingVerification()).isEqualTo(1);
        assertThat(stats.verified()).isEqualTo(2);
        assertThat(stats.critical()).isEqualTo(1);
    }

    @Test
    @DisplayName("Onem derecesi, durum ve proje dagilimlari dogru; hic olmayan degerler 0 gorunur")
    void distributionsAreCorrect() {
        List<Bug> bugs = List.of(
                bug(1, projectA, BugStatus.OPEN, Severity.HIGH, null),
                bug(2, projectA, BugStatus.OPEN, Severity.HIGH, null),
                bug(3, projectB, BugStatus.REOPENED, Severity.LOW, null));
        when(bugService.findVisibleBugs(admin)).thenReturn(bugs);

        DashboardService.Stats stats = dashboardService.build(admin);

        assertThat(stats.bySeverity()).containsEntry(Severity.HIGH, 2L)
                .containsEntry(Severity.LOW, 1L)
                .containsEntry(Severity.CRITICAL, 0L);
        assertThat(stats.byStatus()).containsEntry(BugStatus.OPEN, 2L)
                .containsEntry(BugStatus.REOPENED, 1L)
                .containsEntry(BugStatus.CLOSED, 0L)
                .hasSize(BugStatus.values().length);
        assertThat(stats.byProject()).containsEntry("Proje 1", 2L).containsEntry("Proje 2", 1L);
    }

    @Test
    @DisplayName("Developer performansi: atanan hata sayisi, cozulen sayisi ve yuzde")
    void developerPerformance() {
        User dev2 = TestData.user(3, Role.DEVELOPER);
        List<Bug> bugs = List.of(
                bug(1, projectA, BugStatus.RESOLVED, Severity.HIGH, developer),
                bug(2, projectA, BugStatus.CLOSED, Severity.HIGH, developer),
                bug(3, projectA, BugStatus.IN_PROGRESS, Severity.HIGH, developer),
                bug(4, projectA, BugStatus.ASSIGNED, Severity.HIGH, dev2),
                bug(5, projectA, BugStatus.OPEN, Severity.HIGH, null)); // atanmamis: sayilmaz
        when(bugService.findVisibleBugs(admin)).thenReturn(bugs);

        List<DashboardService.DeveloperStat> devs = dashboardService.build(admin).developers();

        assertThat(devs).containsExactly(
                new DashboardService.DeveloperStat("developer2", 3, 2),
                new DashboardService.DeveloperStat("developer3", 1, 0));
        assertThat(devs.get(0).rate()).isEqualTo(67); // 2/3 = %66.7 -> 67
        assertThat(devs.get(1).rate()).isZero();
    }

    @Test
    @DisplayName("Hic hata yoksa tum sayilar 0 olur ve yuzde hesabi sifira bolme hatasi vermez")
    void emptyDashboard() {
        when(bugService.findVisibleBugs(tester)).thenReturn(List.of());

        DashboardService.Stats stats = dashboardService.build(tester);

        assertThat(stats.total()).isZero();
        assertThat(stats.open()).isZero();
        assertThat(stats.developers()).isEmpty();
        assertThat(stats.recent()).isEmpty();
        assertThat(stats.percent(5)).isZero();
        assertThat(new DashboardService.DeveloperStat("x", 0, 0).rate()).isZero();
    }

    @Test
    @DisplayName("Son hatalar listesi en fazla 8 kayit gosterir")
    void recentIsLimitedToEight() {
        List<Bug> bugs = new ArrayList<>();
        for (long i = 1; i <= 10; i++) {
            bugs.add(bug(i, projectA, BugStatus.OPEN, Severity.LOW, null));
        }
        when(bugService.findVisibleBugs(admin)).thenReturn(bugs);

        DashboardService.Stats stats = dashboardService.build(admin);

        assertThat(stats.recent()).hasSize(8).containsExactlyElementsOf(bugs.subList(0, 8));
        assertThat(stats.percent(5)).isEqualTo(50);
    }

    @Test
    @DisplayName("Dashboard sadece kullanicinin GOREBILDIGI hatalardan hesaplanir")
    void usesOnlyVisibleBugsOfActor() {
        when(bugService.findVisibleBugs(tester)).thenReturn(List.of(bug(1, projectA, BugStatus.OPEN, Severity.LOW, null)));

        assertThat(dashboardService.build(tester).total()).isEqualTo(1);
    }
}
