package com.bugscope.service;

import com.bugscope.exception.BusinessException;
import com.bugscope.model.Bug;
import com.bugscope.model.BugStatus;
import com.bugscope.model.Role;
import com.bugscope.model.User;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.bugscope.model.BugStatus.*;

/**
 * Hata yasam dongusu kurallari (dokuman 4.3 ve 8. bolum).
 * Bu sinif veritabanina dokunmaz; sadece "bu gecis yapilabilir mi?" sorusunu cevaplar.
 * Bu yuzden unit test ile kolayca test edilir.
 */
@Component
public class BugWorkflow {

    /** Hangi durumdan hangi durumlara gecilebilir. Tabloda olmayan gecis yasaktir. */
    private static final Map<BugStatus, Set<BugStatus>> TRANSITIONS = new EnumMap<>(BugStatus.class);

    static {
        TRANSITIONS.put(OPEN, EnumSet.of(ASSIGNED, REJECTED));
        TRANSITIONS.put(ASSIGNED, EnumSet.of(IN_PROGRESS, REJECTED));
        TRANSITIONS.put(IN_PROGRESS, EnumSet.of(RESOLVED));
        TRANSITIONS.put(RESOLVED, EnumSet.of(VERIFIED, REOPENED));
        TRANSITIONS.put(VERIFIED, EnumSet.of(CLOSED));
        TRANSITIONS.put(REOPENED, EnumSet.of(IN_PROGRESS));
        TRANSITIONS.put(CLOSED, EnumSet.of(REOPENED));   // sadece ADMIN (asagida kontrol)
        TRANSITIONS.put(REJECTED, EnumSet.noneOf(BugStatus.class));
    }

    /**
     * Gecis kurallara uymuyorsa hata firlatir.
     * BusinessException: kural ihlali. AccessDeniedException: rol/yetki ihlali.
     */
    public void checkTransition(Bug bug, BugStatus target, User actor) {
        BugStatus current = bug.getStatus();

        if (current == target) {
            throw new BusinessException("Hata zaten " + target + " durumunda.");
        }
        if (!TRANSITIONS.get(current).contains(target)) {
            throw new BusinessException(current + " durumundan " + target + " durumuna gecilemez.");
        }

        Role role = actor.getRole();
        switch (target) {
            case ASSIGNED -> {
                requireRole(role, Role.DEVELOPER, Role.ADMIN);
                if (bug.getAssignee() == null) {
                    throw new BusinessException("ASSIGNED icin once bir developer atanmalidir.");
                }
            }
            case IN_PROGRESS -> {
                if (bug.getAssignee() == null) {
                    throw new BusinessException("Developer atanmadan hata IN_PROGRESS yapilamaz.");
                }
                requireAssignee(bug, actor);
            }
            case RESOLVED -> requireAssignee(bug, actor);
            case VERIFIED, CLOSED -> requireReporterTester(bug, actor);
            case REOPENED -> {
                if (current == CLOSED) {
                    requireRole(role, Role.ADMIN); // kapali hatayi normal kullanici acamaz
                } else {
                    requireReporterTester(bug, actor);
                }
            }
            case REJECTED -> requireRole(role, Role.DEVELOPER, Role.ADMIN);
            case OPEN -> throw new BusinessException("Hata tekrar OPEN durumuna alinamaz.");
        }
    }

    /** Kullanicinin bu hata icin secebilecegi durumlar (ekrandaki butonlar icin). */
    public List<BugStatus> allowedTargets(Bug bug, User actor) {
        return TRANSITIONS.get(bug.getStatus()).stream()
                .filter(target -> target != ASSIGNED) // atama ayri bir islemle yapilir
                .filter(target -> isAllowed(bug, target, actor))
                .toList();
    }

    public boolean isAllowed(Bug bug, BugStatus target, User actor) {
        try {
            checkTransition(bug, target, actor);
            return true;
        } catch (BusinessException | AccessDeniedException e) {
            return false;
        }
    }

    private void requireRole(Role actual, Role... allowed) {
        for (Role r : allowed) {
            if (r == actual) {
                return;
            }
        }
        throw new AccessDeniedException(actual + " rolu bu islemi yapamaz.");
    }

    /** Dogrulama/kapatma/yeniden acma: hatayi raporlayan tester (ilgili tester) veya ADMIN. */
    private void requireReporterTester(Bug bug, User actor) {
        if (actor.getRole() == Role.ADMIN) {
            return;
        }
        if (actor.getRole() != Role.TESTER || !bug.getReporter().getId().equals(actor.getId())) {
            throw new AccessDeniedException("Bu islemi sadece hatayi raporlayan tester yapabilir.");
        }
    }

    private void requireAssignee(Bug bug, User actor) {
        if (actor.getRole() == Role.ADMIN) {
            return;
        }
        if (actor.getRole() != Role.DEVELOPER || bug.getAssignee() == null
                || !bug.getAssignee().getId().equals(actor.getId())) {
            throw new AccessDeniedException("Bu islemi sadece hataya atanmis developer yapabilir.");
        }
    }
}
