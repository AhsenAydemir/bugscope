package com.bugscope.service;

import com.bugscope.exception.BusinessException;
import com.bugscope.model.*;
import com.bugscope.repository.BugRepository;
import com.bugscope.repository.BugStatusHistoryRepository;
import com.bugscope.web.form.BugForm;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** BugService unit testleri: veritabani yerine Mockito ile sahte repository kullanilir. */
@ExtendWith(MockitoExtension.class)
class BugServiceTest {

    @Mock
    private BugRepository bugRepository;
    @Mock
    private BugStatusHistoryRepository historyRepository;
    @Mock
    private ProjectService projectService;
    @Mock
    private UserService userService;

    private BugService bugService;

    private User developer;
    private User tester;
    private Project project;

    @BeforeEach
    void setUp() {
        bugService = new BugService(bugRepository, historyRepository, projectService, userService, new BugWorkflow());
        developer = TestData.user(2, Role.DEVELOPER);
        tester = TestData.user(4, Role.TESTER);
        project = TestData.project(1, developer, tester);
    }

    private BugForm validForm() {
        BugForm f = new BugForm();
        f.setTitle("Login sayfasi cokuyor");
        f.setDescription("Hatali parola girince uygulama cokuyor");
        f.setStepsToReproduce("1. Login sayfasini ac 2. Yanlis sifre gir");
        f.setExpectedResult("Hata mesaji gosterilmeli");
        f.setActualResult("500 hatasi");
        f.setSeverity(Severity.HIGH);
        return f;
    }

    @Test
    @DisplayName("Tester gecerli rapor olusturur; durum OPEN olur ve gecmise yazilir")
    void testerCreatesBug() {
        when(projectService.getProject(1L, tester)).thenReturn(project);
        when(bugRepository.existsByProjectAndTitleIgnoreCaseAndStatusNotIn(eq(project), anyString(), anyCollection()))
                .thenReturn(false);
        when(bugRepository.save(any(Bug.class))).thenAnswer(inv -> inv.getArgument(0));

        Bug bug = bugService.createBug(1L, validForm(), tester);

        assertThat(bug.getStatus()).isEqualTo(BugStatus.OPEN);
        assertThat(bug.getReporter()).isEqualTo(tester);
        ArgumentCaptor<BugStatusHistory> captor = ArgumentCaptor.forClass(BugStatusHistory.class);
        verify(historyRepository).save(captor.capture());
        assertThat(captor.getValue().getToStatus()).isEqualTo(BugStatus.OPEN);
        assertThat(captor.getValue().getChangedBy()).isEqualTo(tester);
    }

    @Test
    @DisplayName("Ayni projede ayni baslikli acik hata varsa yeni rapor kabul edilmez")
    void duplicateBugIsRejected() {
        when(projectService.getProject(1L, tester)).thenReturn(project);
        when(bugRepository.existsByProjectAndTitleIgnoreCaseAndStatusNotIn(eq(project), anyString(), anyCollection()))
                .thenReturn(true);

        assertThatThrownBy(() -> bugService.createBug(1L, validForm(), tester))
                .isInstanceOf(BusinessException.class);
        verify(bugRepository, never()).save(any());
    }

    @Test
    @DisplayName("Developer hata raporu olusturamaz")
    void developerCannotCreateBug() {
        assertThatThrownBy(() -> bugService.createBug(1L, validForm(), developer))
                .isInstanceOf(AccessDeniedException.class);
        verify(bugRepository, never()).save(any());
    }

    @Test
    @DisplayName("Proje uyesi olmayan kullanici hatayi goremez")
    void nonMemberCannotSeeBug() {
        Bug bug = TestData.bug(10, project, tester, BugStatus.OPEN);
        User outsider = TestData.user(99, Role.TESTER);
        when(bugRepository.findById(10L)).thenReturn(Optional.of(bug));
        doThrow(new AccessDeniedException("uye degil")).when(projectService).checkAccess(project, outsider);

        assertThatThrownBy(() -> bugService.getBug(10L, outsider))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Developer hatayi kendi uzerine alinca durum ASSIGNED olur")
    void developerAssignsToSelf() {
        Bug bug = TestData.bug(10, project, tester, BugStatus.OPEN);
        when(bugRepository.findById(10L)).thenReturn(Optional.of(bug));
        when(userService.getById(developer.getId())).thenReturn(developer);
        when(bugRepository.save(any(Bug.class))).thenAnswer(inv -> inv.getArgument(0));

        Bug result = bugService.assign(10L, developer.getId(), developer);

        assertThat(result.getStatus()).isEqualTo(BugStatus.ASSIGNED);
        assertThat(result.getAssignee()).isEqualTo(developer);
        verify(historyRepository).save(any(BugStatusHistory.class));
    }

    @Test
    @DisplayName("Tester hata atamasi yapamaz")
    void testerCannotAssign() {
        Bug bug = TestData.bug(10, project, tester, BugStatus.OPEN);
        when(bugRepository.findById(10L)).thenReturn(Optional.of(bug));

        assertThatThrownBy(() -> bugService.assign(10L, developer.getId(), tester))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(bug.getAssignee()).isNull();
    }

    @Test
    @DisplayName("RESOLVED icin cozum aciklamasi zorunludur")
    void resolveRequiresNote() {
        Bug bug = TestData.bug(10, project, tester, BugStatus.IN_PROGRESS);
        bug.setAssignee(developer);
        when(bugRepository.findById(10L)).thenReturn(Optional.of(bug));

        assertThatThrownBy(() -> bugService.changeStatus(10L, BugStatus.RESOLVED, "  ", developer))
                .isInstanceOf(BusinessException.class);
        assertThat(bug.getStatus()).isEqualTo(BugStatus.IN_PROGRESS);
    }

    @Test
    @DisplayName("Gecerli durum degisikligi kaydedilir ve gecmise eski/yeni durum yazilir")
    void validStatusChangeIsRecorded() {
        Bug bug = TestData.bug(10, project, tester, BugStatus.IN_PROGRESS);
        bug.setAssignee(developer);
        when(bugRepository.findById(10L)).thenReturn(Optional.of(bug));
        when(bugRepository.save(any(Bug.class))).thenAnswer(inv -> inv.getArgument(0));

        bugService.changeStatus(10L, BugStatus.RESOLVED, "Null kontrolu eklendi", developer);

        assertThat(bug.getStatus()).isEqualTo(BugStatus.RESOLVED);
        assertThat(bug.getResolutionNote()).isEqualTo("Null kontrolu eklendi");
        ArgumentCaptor<BugStatusHistory> captor = ArgumentCaptor.forClass(BugStatusHistory.class);
        verify(historyRepository).save(captor.capture());
        assertThat(captor.getValue().getFromStatus()).isEqualTo(BugStatus.IN_PROGRESS);
        assertThat(captor.getValue().getToStatus()).isEqualTo(BugStatus.RESOLVED);
    }

    @Test
    @DisplayName("Tester onem derecesini degistiremez")
    void testerCannotChangeSeverity() {
        Bug bug = TestData.bug(10, project, tester, BugStatus.OPEN);
        when(bugRepository.findById(10L)).thenReturn(Optional.of(bug));

        assertThatThrownBy(() -> bugService.updateSeverity(10L, Severity.LOW, tester))
                .isInstanceOf(AccessDeniedException.class);
    }
}
