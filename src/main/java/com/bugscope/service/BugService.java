package com.bugscope.service;

import com.bugscope.exception.BusinessException;
import com.bugscope.exception.NotFoundException;
import com.bugscope.model.*;
import com.bugscope.repository.BugRepository;
import com.bugscope.repository.BugStatusHistoryRepository;
import com.bugscope.web.form.BugForm;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BugService {

    /** Bu durumlardaki hatalar "bitmis" sayilir; ayni baslikla yeni rapor acilabilir. */
    private static final EnumSet<BugStatus> FINISHED = EnumSet.of(BugStatus.CLOSED, BugStatus.REJECTED);

    private final BugRepository bugRepository;
    private final BugStatusHistoryRepository historyRepository;
    private final ProjectService projectService;
    private final UserService userService;
    private final BugWorkflow workflow;

    /** Yeni hata raporu. Sadece projenin TESTER uyesi (veya ADMIN) olusturabilir. */
    @Transactional
    public Bug createBug(Long projectId, BugForm form, User actor) {
        if (actor.getRole() == Role.DEVELOPER) {
            throw new AccessDeniedException("Hata raporunu TESTER olusturur.");
        }
        Project project = projectService.getProject(projectId, actor);

        String title = form.getTitle().trim();
        if (bugRepository.existsByProjectAndTitleIgnoreCaseAndStatusNotIn(project, title, FINISHED)) {
            throw new BusinessException("Bu projede ayni baslikla acik bir hata raporu zaten var.");
        }

        Bug bug = new Bug();
        bug.setTitle(title);
        bug.setDescription(form.getDescription().trim());
        bug.setStepsToReproduce(form.getStepsToReproduce());
        bug.setExpectedResult(form.getExpectedResult());
        bug.setActualResult(form.getActualResult());
        bug.setSeverity(form.getSeverity());
        bug.setStatus(BugStatus.OPEN);
        bug.setProject(project);
        bug.setReporter(actor);

        Bug saved = bugRepository.save(bug);
        historyRepository.save(new BugStatusHistory(saved, null, BugStatus.OPEN, actor, "Hata raporu olusturuldu"));
        return saved;
    }

    public Bug getBug(Long bugId, User actor) {
        Bug bug = bugRepository.findById(bugId)
                .orElseThrow(() -> new NotFoundException("Hata bulunamadi: " + bugId));
        projectService.checkAccess(bug.getProject(), actor);
        return bug;
    }

    /** Projenin hatalari; severity verilirse ona gore filtrelenir. */
    public List<Bug> listBugs(Long projectId, Severity severity, User actor) {
        Project project = projectService.getProject(projectId, actor);
        if (severity == null) {
            return bugRepository.findByProjectOrderByCreatedAtDesc(project);
        }
        return bugRepository.findByProjectAndSeverityOrderByCreatedAtDesc(project, severity);
    }

    /**
     * Hatayi bir developer'a atar. DEVELOPER sadece kendini atayabilir, ADMIN herhangi bir
     * proje uyesi developer'i atayabilir. Durum ASSIGNED olur.
     */
    @Transactional
    public Bug assign(Long bugId, Long developerId, User actor) {
        Bug bug = getBug(bugId, actor);
        if (actor.getRole() == Role.TESTER) {
            throw new AccessDeniedException("TESTER hata atamasi yapamaz.");
        }
        if (actor.getRole() == Role.DEVELOPER && !actor.getId().equals(developerId)) {
            throw new AccessDeniedException("DEVELOPER sadece kendini atayabilir.");
        }
        User developer = userService.getById(developerId);
        if (developer.getRole() != Role.DEVELOPER) {
            throw new BusinessException("Hata sadece DEVELOPER rolundeki kullaniciya atanabilir.");
        }
        if (!bug.getProject().hasMember(developer)) {
            throw new BusinessException("Developer bu projenin uyesi degil.");
        }

        User previous = bug.getAssignee();
        bug.setAssignee(developer);
        try {
            workflow.checkTransition(bug, BugStatus.ASSIGNED, actor);
        } catch (RuntimeException e) {
            bug.setAssignee(previous);
            throw e;
        }
        return applyStatus(bug, BugStatus.ASSIGNED, actor, "Atanan: " + developer.getUsername());
    }

    /** Durum degisikligi. Kurallar BugWorkflow'da, kayit burada. */
    @Transactional
    public Bug changeStatus(Long bugId, BugStatus target, String note, User actor) {
        Bug bug = getBug(bugId, actor);
        if (target == BugStatus.ASSIGNED) {
            throw new BusinessException("Atama icin 'Uzerime al' islemini kullanin.");
        }
        workflow.checkTransition(bug, target, actor);

        if (target == BugStatus.RESOLVED) {
            if (note == null || note.isBlank()) {
                throw new BusinessException("RESOLVED icin cozum aciklamasi zorunludur.");
            }
            bug.setResolutionNote(note.trim());
        }
        return applyStatus(bug, target, actor, note);
    }

    /** Onem derecesini sadece DEVELOPER veya ADMIN degistirebilir. */
    @Transactional
    public Bug updateSeverity(Long bugId, Severity severity, User actor) {
        Bug bug = getBug(bugId, actor);
        if (actor.getRole() == Role.TESTER) {
            throw new AccessDeniedException("TESTER onem derecesini degistiremez.");
        }
        if (bug.getStatus() == BugStatus.CLOSED) {
            throw new BusinessException("Kapali hata degistirilemez.");
        }
        bug.setSeverity(severity);
        return bugRepository.save(bug);
    }

    public List<BugStatusHistory> getHistory(Bug bug) {
        return historyRepository.findByBugOrderByChangedAtAsc(bug);
    }

    private Bug applyStatus(Bug bug, BugStatus target, User actor, String note) {
        BugStatus from = bug.getStatus();
        bug.setStatus(target);
        Bug saved = bugRepository.save(bug);
        historyRepository.save(new BugStatusHistory(saved, from, target, actor, note));
        return saved;
    }
}
