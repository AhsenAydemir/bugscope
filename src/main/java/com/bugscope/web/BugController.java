package com.bugscope.web;

import com.bugscope.model.Bug;
import com.bugscope.model.BugStatus;
import com.bugscope.model.Severity;
import com.bugscope.model.User;
import com.bugscope.service.BugFilter;
import com.bugscope.service.BugService;
import com.bugscope.service.ProjectService;
import com.bugscope.service.BugWorkflow;
import com.bugscope.service.CommentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@Controller
@RequestMapping("/bugs")
@RequiredArgsConstructor
public class BugController {

    private final BugService bugService;
    private final CommentService commentService;
    private final BugWorkflow workflow;
    private final ProjectService projectService;
    private final CurrentUser currentUser;

    /** Tum gorunur hatalar; proje, durum, onem ve metne gore filtrelenebilir. */
    @GetMapping
    public String list(@RequestParam(required = false) Long projectId,
                       @RequestParam(required = false) BugStatus status,
                       @RequestParam(required = false) Severity severity,
                       @RequestParam(required = false) String q,
                       Principal principal, Model model) {
        User user = currentUser.get(principal);
        BugFilter filter = new BugFilter(projectId, status, severity, q);
        model.addAttribute("bugs", bugService.search(filter, user));
        model.addAttribute("filter", filter);
        model.addAttribute("projects", projectService.findVisibleProjects(user));
        model.addAttribute("statuses", BugStatus.values());
        model.addAttribute("severities", Severity.values());
        return "bugs/list";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Principal principal, Model model) {
        User user = currentUser.get(principal);
        Bug bug = bugService.getBug(id, user);
        model.addAttribute("bug", bug);
        model.addAttribute("currentUser", user);
        model.addAttribute("history", bugService.getHistory(bug));
        model.addAttribute("comments", commentService.getComments(bug));
        model.addAttribute("allowedStatuses", workflow.allowedTargets(bug, user));
        model.addAttribute("severities", Severity.values());
        return "bugs/detail";
    }

    /** Developer hatayi kendi uzerine alir. */
    @PostMapping("/{id}/assign")
    public String assignToMe(@PathVariable Long id, Principal principal) {
        User user = currentUser.get(principal);
        bugService.assign(id, user.getId(), user);
        return "redirect:/bugs/" + id;
    }

    @PostMapping("/{id}/status")
    public String changeStatus(@PathVariable Long id, @RequestParam BugStatus status,
                               @RequestParam(required = false) String note, Principal principal) {
        bugService.changeStatus(id, status, note, currentUser.get(principal));
        return "redirect:/bugs/" + id;
    }

    @PostMapping("/{id}/severity")
    public String changeSeverity(@PathVariable Long id, @RequestParam Severity severity, Principal principal) {
        bugService.updateSeverity(id, severity, currentUser.get(principal));
        return "redirect:/bugs/" + id;
    }

    @PostMapping("/{id}/comments")
    public String addComment(@PathVariable Long id, @RequestParam String content, Principal principal) {
        commentService.addComment(id, content, currentUser.get(principal));
        return "redirect:/bugs/" + id;
    }
}
