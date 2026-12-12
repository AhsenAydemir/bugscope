package com.bugscope.web;

import com.bugscope.model.User;
import com.bugscope.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.security.Principal;

/** Giris sonrasi acilan ana sayfa: rol bazli istatistikler. */
@Controller
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;
    private final CurrentUser currentUser;

    @GetMapping("/")
    public String dashboard(Principal principal, Model model) {
        User user = currentUser.get(principal);
        model.addAttribute("stats", dashboardService.build(user));
        model.addAttribute("currentUser", user);
        return "dashboard";
    }
}
