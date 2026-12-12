package com.bugscope.service;

import com.bugscope.exception.BusinessException;
import com.bugscope.model.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import static com.bugscope.model.BugStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/** Durum akisi kurallarinin unit testleri (dokuman 8. bolum). */
class BugWorkflowTest {

    private BugWorkflow workflow;
    private User admin;
    private User developer;
    private User otherDeveloper;
    private User tester;
    private Project project;

    @BeforeEach
    void setUp() {
        workflow = new BugWorkflow();
        admin = TestData.user(1, Role.ADMIN);
        developer = TestData.user(2, Role.DEVELOPER);
        otherDeveloper = TestData.user(3, Role.DEVELOPER);
        tester = TestData.user(4, Role.TESTER);
        project = TestData.project(1, developer, otherDeveloper, tester);
    }

    private Bug bug(BugStatus status, User assignee) {
        Bug b = TestData.bug(1, project, tester, status);
        b.setAssignee(assignee);
        return b;
    }

    @Test
    @DisplayName("Yeni rapor dogrudan VERIFIED yapilamaz")
    void openCannotGoToVerified() {
        assertThatThrownBy(() -> workflow.checkTransition(bug(OPEN, null), VERIFIED, tester))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Developer atanmadan hata IN_PROGRESS yapilamaz")
    void inProgressRequiresAssignee() {
        Bug b = bug(ASSIGNED, null);
        assertThatThrownBy(() -> workflow.checkTransition(b, IN_PROGRESS, developer))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Developer atanmadan");
    }

    @Test
    @DisplayName("OPEN durumundaki hata IN_PROGRESS'e atlayamaz")
    void openCannotSkipToInProgress() {
        assertThatThrownBy(() -> workflow.checkTransition(bug(OPEN, null), IN_PROGRESS, developer))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Atanmis developer hatayi IN_PROGRESS yapabilir")
    void assignedDeveloperCanStartWork() {
        assertDoesNotThrow(() -> workflow.checkTransition(bug(ASSIGNED, developer), IN_PROGRESS, developer));
    }

    @Test
    @DisplayName("Baska bir developer, atanmamis oldugu hatayi IN_PROGRESS yapamaz")
    void otherDeveloperCannotStartWork() {
        assertThatThrownBy(() -> workflow.checkTransition(bug(ASSIGNED, developer), IN_PROGRESS, otherDeveloper))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Tester hatayi RESOLVED yapamaz")
    void testerCannotResolve() {
        assertThatThrownBy(() -> workflow.checkTransition(bug(IN_PROGRESS, developer), RESOLVED, tester))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Cozulmemis (IN_PROGRESS) hata VERIFIED yapilamaz")
    void unresolvedCannotBeVerified() {
        assertThatThrownBy(() -> workflow.checkTransition(bug(IN_PROGRESS, developer), VERIFIED, tester))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Tester RESOLVED hatayi dogrulayabilir veya yeniden acabilir")
    void testerCanVerifyOrReopenResolved() {
        assertDoesNotThrow(() -> workflow.checkTransition(bug(RESOLVED, developer), VERIFIED, tester));
        assertDoesNotThrow(() -> workflow.checkTransition(bug(RESOLVED, developer), REOPENED, tester));
    }

    @Test
    @DisplayName("Developer kendi cozdugu hatayi VERIFIED yapamaz")
    void developerCannotVerify() {
        assertThatThrownBy(() -> workflow.checkTransition(bug(RESOLVED, developer), VERIFIED, developer))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Tester tarafindan dogrulanmayan hata CLOSED yapilamaz")
    void notVerifiedCannotBeClosed() {
        assertThatThrownBy(() -> workflow.checkTransition(bug(RESOLVED, developer), CLOSED, tester))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("VERIFIED hata tester tarafindan CLOSED yapilabilir")
    void verifiedCanBeClosed() {
        assertDoesNotThrow(() -> workflow.checkTransition(bug(VERIFIED, developer), CLOSED, tester));
    }

    @Test
    @DisplayName("CLOSED hata tester veya developer tarafindan yeniden acilamaz")
    void closedCannotBeReopenedByNormalUsers() {
        assertThatThrownBy(() -> workflow.checkTransition(bug(CLOSED, developer), REOPENED, tester))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> workflow.checkTransition(bug(CLOSED, developer), REOPENED, developer))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("CLOSED hatayi sadece ADMIN yeniden acabilir")
    void adminCanReopenClosed() {
        assertDoesNotThrow(() -> workflow.checkTransition(bug(CLOSED, developer), REOPENED, admin));
    }

    @Test
    @DisplayName("Tester hatayi REJECTED yapamaz, developer yapabilir")
    void onlyDeveloperOrAdminCanReject() {
        assertThatThrownBy(() -> workflow.checkTransition(bug(OPEN, null), REJECTED, tester))
                .isInstanceOf(AccessDeniedException.class);
        assertDoesNotThrow(() -> workflow.checkTransition(bug(OPEN, null), REJECTED, developer));
    }

    @Test
    @DisplayName("Ayni duruma gecis reddedilir")
    void sameStatusIsRejected() {
        assertThatThrownBy(() -> workflow.checkTransition(bug(OPEN, null), OPEN, admin))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Ekrandaki secenekler role gore filtrelenir")
    void allowedTargetsDependOnRole() {
        assertThat(workflow.allowedTargets(bug(RESOLVED, developer), tester)).containsExactlyInAnyOrder(VERIFIED, REOPENED);
        assertThat(workflow.allowedTargets(bug(RESOLVED, developer), developer)).isEmpty();
        assertThat(workflow.allowedTargets(bug(ASSIGNED, developer), developer)).containsExactlyInAnyOrder(IN_PROGRESS, REJECTED);
    }
}
