package com.bugscope.web;

import com.bugscope.exception.BusinessException;
import com.bugscope.model.Bug;
import com.bugscope.model.Project;
import com.bugscope.model.Severity;
import com.bugscope.model.User;
import com.bugscope.service.BugFilter;
import com.bugscope.service.BugService;
import com.bugscope.service.ProjectService;
import com.bugscope.service.SimilarBugService;
import com.bugscope.web.form.BugForm;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;
    private final BugService bugService;
    private final SimilarBugService similarBugService;
    private final CurrentUser currentUser;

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
        model.addAttribute("bugs", bugService.search(new BugFilter(id, null, severity, null), user));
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

    /**
     * Kaydetmeden once benzer hatalar aranir. Benzer varsa form tekrar gosterilir ve
     * kullanici "yine de kaydet" isaretlerse kayit yapilir (dokuman 4.1).
     */
    @PostMapping("/projects/{id}/bugs")
    public String createBug(@PathVariable Long id, @Valid @ModelAttribute("form") BugForm form,
                            BindingResult result, Principal principal, Model model) {
        User user = currentUser.get(principal);
        Project project = projectService.getProject(id, user);
        if (!result.hasErrors()) {
            List<Bug> similar = form.isConfirmSimilar() ? List.of()
                    : similarBugService.findSimilar(project, form.getTitle(), form.getDescription());
            if (similar.isEmpty()) {
                try {
                    Long bugId = bugService.createBug(id, form, user).getId();
                    return "redirect:/bugs/" + bugId;
                } catch (BusinessException e) {
                    model.addAttribute("errorMessage", e.getMessage());
                }
            } else {
                model.addAttribute("similarBugs", similar);
            }
        }
        model.addAttribute("project", project);
        model.addAttribute("severities", Severity.values());
        return "bugs/new";
    }
}
