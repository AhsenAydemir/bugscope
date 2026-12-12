package com.bugscope.web;

import com.bugscope.exception.BusinessException;
import com.bugscope.model.Project;
import com.bugscope.model.Severity;
import com.bugscope.model.User;
import com.bugscope.service.BugService;
import com.bugscope.service.ProjectService;
import com.bugscope.web.form.BugForm;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@Controller
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;
    private final BugService bugService;
    private final CurrentUser currentUser;

    @GetMapping("/")
    public String home() {
        return "redirect:/projects";
    }

    @GetMapping("/projects")
    public String list(Principal principal, Model model) {
        User user = currentUser.get(principal);
        model.addAttribute("projects", projectService.findVisibleProjects(user));
        return "projects/list";
    }

    @GetMapping("/projects/{id}")
    public String detail(@PathVariable Long id, @RequestParam(required = false) Severity severity,
                         Principal principal, Model model) {
        User user = currentUser.get(principal);
        model.addAttribute("project", projectService.getProject(id, user));
        model.addAttribute("bugs", bugService.listBugs(id, severity, user));
        model.addAttribute("severities", Severity.values());
        model.addAttribute("selectedSeverity", severity);
        return "projects/detail";
    }

    @GetMapping("/projects/{id}/bugs/new")
    public String newBug(@PathVariable Long id, Principal principal, Model model) {
        Project project = projectService.getProject(id, currentUser.get(principal));
        model.addAttribute("project", project);
        model.addAttribute("form", new BugForm());
        model.addAttribute("severities", Severity.values());
        return "bugs/new";
    }

    @PostMapping("/projects/{id}/bugs")
    public String createBug(@PathVariable Long id, @Valid @ModelAttribute("form") BugForm form,
                            BindingResult result, Principal principal, Model model) {
        User user = currentUser.get(principal);
        if (!result.hasErrors()) {
            try {
                Long bugId = bugService.createBug(id, form, user).getId();
                return "redirect:/bugs/" + bugId;
            } catch (BusinessException e) {
                model.addAttribute("errorMessage", e.getMessage());
            }
        }
        model.addAttribute("project", projectService.getProject(id, user));
        model.addAttribute("severities", Severity.values());
        return "bugs/new";
    }
}
