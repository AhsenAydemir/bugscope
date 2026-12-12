package com.bugscope.service;

import com.bugscope.exception.BusinessException;
import com.bugscope.exception.NotFoundException;
import com.bugscope.model.Project;
import com.bugscope.model.Role;
import com.bugscope.model.User;
import com.bugscope.repository.ProjectRepository;
import com.bugscope.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;

    /** ADMIN tum projeleri, digerleri sadece uye olduklari projeleri gorur. */
    public List<Project> findVisibleProjects(User actor) {
        if (actor.getRole() == Role.ADMIN) {
            return projectRepository.findAll();
        }
        return projectRepository.findByMembersContaining(actor);
    }

    public Project getProject(Long id, User actor) {
        Project project = projectRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Proje bulunamadi: " + id));
        checkAccess(project, actor);
        return project;
    }

    /** Proje uyesi olmayan kullanici projeye ve hatalarina erisemez. */
    public void checkAccess(Project project, User actor) {
        if (actor.getRole() == Role.ADMIN) {
            return;
        }
        if (!project.hasMember(actor)) {
            throw new AccessDeniedException("Bu projenin uyesi degilsiniz.");
        }
    }

    @Transactional
    public Project createProject(String name, String description, User actor) {
        UserService.requireAdmin(actor);
        if (projectRepository.existsByNameIgnoreCase(name.trim())) {
            throw new BusinessException("Bu isimde bir proje zaten var.");
        }
        return projectRepository.save(new Project(name.trim(), description));
    }

    @Transactional
    public Project addMember(Long projectId, Long userId, User actor) {
        UserService.requireAdmin(actor);
        Project project = getProject(projectId, actor);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Kullanici bulunamadi: " + userId));
        if (user.getRole() == Role.ADMIN) {
            throw new BusinessException("Projelere sadece TESTER veya DEVELOPER eklenebilir.");
        }
        project.getMembers().add(user);
        return projectRepository.save(project);
    }

    @Transactional
    public Project removeMember(Long projectId, Long userId, User actor) {
        UserService.requireAdmin(actor);
        Project project = getProject(projectId, actor);
        project.getMembers().removeIf(m -> m.getId().equals(userId));
        return projectRepository.save(project);
    }
}
