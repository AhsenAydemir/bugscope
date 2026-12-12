package com.bugscope.web;

import com.bugscope.exception.BusinessException;
import com.bugscope.model.Role;
import com.bugscope.model.User;
import com.bugscope.service.ProjectService;
import com.bugscope.service.UserService;
import com.bugscope.web.form.ProjectForm;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

/** Sadece ADMIN: URL kurali SecurityConfig'te, ek kontrol service katmaninda. */
@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final UserService userService;
    private final ProjectService projectService;
    private final CurrentUser currentUser;

    @GetMapping("/users")
    public String users(Principal principal, Model model) {
        model.addAttribute("users", userService.findAll(currentUser.get(principal)));
        model.addAttribute("roles", Role.values());
        return "admin/users";
    }

    @PostMapping("/users/{id}/role")
    public String changeRole(@PathVariable Long id, @RequestParam Role role, Principal principal) {
        userService.changeRole(id, role, currentUser.get(principal));
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/active")
    public String setActive(@PathVariable Long id, @RequestParam boolean active, Principal principal) {
        userService.setActive(id, active, currentUser.get(principal));
        return "redirect:/admin/users";
    }

    @GetMapping("/projects")
    public String projects(Principal principal, Model model) {
        User admin = currentUser.get(principal);
        fillProjectsPage(admin, model);
        model.addAttribute("form", new ProjectForm());
        return "admin/projects";
    }

    @PostMapping("/projects")
    public String createProject(@Valid @ModelAttribute("form") ProjectForm form, BindingResult result,
                                Principal principal, Model model) {
        User admin = currentUser.get(principal);
        if (!result.hasErrors()) {
            try {
                projectService.createProject(form.getName(), form.getDescription(), admin);
                return "redirect:/admin/projects";
            } catch (BusinessException e) {
                model.addAttribute("errorMessage", e.getMessage());
            }
        }
        fillProjectsPage(admin, model);
        return "admin/projects";
    }

    @GetMapping("/projects/{id}/edit")
    public String editProject(@PathVariable Long id, Principal principal, Model model) {
        var project = projectService.getProject(id, currentUser.get(principal));
        ProjectForm form = new ProjectForm();
        form.setName(project.getName());
        form.setDescription(project.getDescription());
        model.addAttribute("form", form);
        model.addAttribute("projectId", id);
        return "admin/project-edit";
    }

    @PostMapping("/projects/{id}/edit")
    public String updateProject(@PathVariable Long id, @Valid @ModelAttribute("form") ProjectForm form,
                                BindingResult result, Principal principal, Model model) {
        if (!result.hasErrors()) {
            try {
                projectService.updateProject(id, form.getName(), form.getDescription(), currentUser.get(principal));
                return "redirect:/admin/projects";
            } catch (BusinessException e) {
                model.addAttribute("errorMessage", e.getMessage());
            }
        }
        model.addAttribute("projectId", id);
        return "admin/project-edit";
    }

    @PostMapping("/projects/{id}/delete")
    public String deleteProject(@PathVariable Long id, Principal principal) {
        projectService.deleteProject(id, currentUser.get(principal));
        return "redirect:/admin/projects";
    }

    @PostMapping("/projects/{id}/members")
    public String addMember(@PathVariable Long id, @RequestParam Long userId, Principal principal) {
        projectService.addMember(id, userId, currentUser.get(principal));
        return "redirect:/admin/projects";
    }

    @PostMapping("/projects/{id}/members/{userId}/remove")
    public String removeMember(@PathVariable Long id, @PathVariable Long userId, Principal principal) {
        projectService.removeMember(id, userId, currentUser.get(principal));
        return "redirect:/admin/projects";
    }

    private void fillProjectsPage(User admin, Model model) {
        model.addAttribute("projects", projectService.findVisibleProjects(admin));
        model.addAttribute("users", userService.findAll(admin).stream()
                .filter(u -> u.getRole() != Role.ADMIN).toList());
    }
}
