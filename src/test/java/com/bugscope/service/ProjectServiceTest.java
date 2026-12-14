package com.bugscope.service;

import com.bugscope.exception.BusinessException;
import com.bugscope.exception.NotFoundException;
import com.bugscope.model.Project;
import com.bugscope.model.Role;
import com.bugscope.model.User;
import com.bugscope.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** ProjectService unit testleri: proje erisimi, ADMIN yetkisi, isim tekrari, uye yonetimi. */
@ExtendWith(MockitoExtension.class)
class ProjectServiceTest {

    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private BugRepository bugRepository;
    @Mock
    private BugStatusHistoryRepository historyRepository;
    @Mock
    private CommentRepository commentRepository;

    private ProjectService projectService;

    private User admin;
    private User developer;
    private User tester;
    private Project project;

    @BeforeEach
    void setUp() {
        projectService = new ProjectService(projectRepository, userRepository, bugRepository,
                historyRepository, commentRepository);
        admin = TestData.user(1, Role.ADMIN);
        developer = TestData.user(2, Role.DEVELOPER);
        tester = TestData.user(4, Role.TESTER);
        project = TestData.project(1, developer);
    }

    // ---- Erisim kurallari ----

    @Test
    @DisplayName("ADMIN tum projeleri gorur")
    void adminSeesAllProjects() {
        when(projectRepository.findAll()).thenReturn(List.of(project));

        assertThat(projectService.findVisibleProjects(admin)).containsExactly(project);
        verify(projectRepository, never()).findByMembersContaining(any());
    }

    @Test
    @DisplayName("ADMIN olmayan kullanici sadece uye oldugu projeleri gorur")
    void memberSeesOnlyOwnProjects() {
        when(projectRepository.findByMembersContaining(developer)).thenReturn(List.of(project));

        assertThat(projectService.findVisibleProjects(developer)).containsExactly(project);
        verify(projectRepository, never()).findAll();
    }

    @Test
    @DisplayName("Proje uyesi projeyi acabilir")
    void memberCanOpenProject() {
        when(projectRepository.findById(1L)).thenReturn(Optional.of(project));

        assertThat(projectService.getProject(1L, developer)).isEqualTo(project);
    }

    @Test
    @DisplayName("Uye olmayan kullanici projeye erisemez")
    void nonMemberCannotOpenProject() {
        when(projectRepository.findById(1L)).thenReturn(Optional.of(project));

        assertThatThrownBy(() -> projectService.getProject(1L, tester))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("Olmayan proje istenirse NotFoundException firlatilir")
    void missingProjectThrowsNotFound() {
        when(projectRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> projectService.getProject(99L, admin))
                .isInstanceOf(NotFoundException.class);
    }

    // ---- Proje olusturma / guncelleme / silme ----

    @Test
    @DisplayName("ADMIN proje olusturur; isimdeki bosluklar kirpilir")
    void adminCreatesProject() {
        when(projectRepository.existsByNameIgnoreCase("Mobil Uygulama")).thenReturn(false);
        when(projectRepository.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));

        Project created = projectService.createProject("  Mobil Uygulama ", "aciklama", admin);

        assertThat(created.getName()).isEqualTo("Mobil Uygulama");
    }

    @Test
    @DisplayName("ADMIN olmayan kullanici proje olusturamaz")
    void nonAdminCannotCreateProject() {
        assertThatThrownBy(() -> projectService.createProject("Yeni", "x", developer))
                .isInstanceOf(AccessDeniedException.class);
        verify(projectRepository, never()).save(any());
    }

    @Test
    @DisplayName("Ayni isimde ikinci proje olusturulamaz")
    void duplicateProjectNameIsRejected() {
        when(projectRepository.existsByNameIgnoreCase("Proje 1")).thenReturn(true);

        assertThatThrownBy(() -> projectService.createProject("Proje 1", "x", admin))
                .isInstanceOf(BusinessException.class);
        verify(projectRepository, never()).save(any());
    }

    @Test
    @DisplayName("Guncellemede baska projenin ismi alinamaz")
    void updateRejectsNameOfAnotherProject() {
        when(projectRepository.findById(1L)).thenReturn(Optional.of(project));
        when(projectRepository.existsByNameIgnoreCase("Baska Proje")).thenReturn(true);

        assertThatThrownBy(() -> projectService.updateProject(1L, "Baska Proje", "x", admin))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Projenin kendi ismi korunarak aciklamasi guncellenebilir")
    void updateKeepsOwnName() {
        when(projectRepository.findById(1L)).thenReturn(Optional.of(project));
        when(projectRepository.save(project)).thenReturn(project);

        Project updated = projectService.updateProject(1L, "proje 1", "yeni aciklama", admin);

        assertThat(updated.getDescription()).isEqualTo("yeni aciklama");
        verify(projectRepository, never()).existsByNameIgnoreCase(any());
    }

    @Test
    @DisplayName("Proje silinince once yorum, gecmis ve hatalar, en son proje silinir")
    void deleteRemovesChildRecordsFirst() {
        when(projectRepository.findById(1L)).thenReturn(Optional.of(project));

        projectService.deleteProject(1L, admin);

        InOrder order = inOrder(commentRepository, historyRepository, bugRepository, projectRepository);
        order.verify(commentRepository).deleteByBugProject(project);
        order.verify(historyRepository).deleteByBugProject(project);
        order.verify(bugRepository).deleteByProject(project);
        order.verify(projectRepository).delete(project);
    }

    // ---- Uye yonetimi ----

    @Test
    @DisplayName("ADMIN projeye TESTER uye ekleyebilir")
    void adminAddsTesterAsMember() {
        when(projectRepository.findById(1L)).thenReturn(Optional.of(project));
        when(userRepository.findById(4L)).thenReturn(Optional.of(tester));
        when(projectRepository.save(project)).thenReturn(project);

        Project result = projectService.addMember(1L, 4L, admin);

        assertThat(result.hasMember(tester)).isTrue();
    }

    @Test
    @DisplayName("ADMIN rolundeki kullanici projeye uye yapilamaz")
    void adminUserCannotBeAddedAsMember() {
        User otherAdmin = TestData.user(9, Role.ADMIN);
        when(projectRepository.findById(1L)).thenReturn(Optional.of(project));
        when(userRepository.findById(9L)).thenReturn(Optional.of(otherAdmin));

        assertThatThrownBy(() -> projectService.addMember(1L, 9L, admin))
                .isInstanceOf(BusinessException.class);
        verify(projectRepository, never()).save(any());
    }

    @Test
    @DisplayName("ADMIN projeden uye cikarabilir")
    void adminRemovesMember() {
        when(projectRepository.findById(1L)).thenReturn(Optional.of(project));
        when(projectRepository.save(project)).thenReturn(project);

        Project result = projectService.removeMember(1L, 2L, admin);

        assertThat(result.hasMember(developer)).isFalse();
    }
}
