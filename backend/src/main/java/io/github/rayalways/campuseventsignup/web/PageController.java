package io.github.rayalways.campuseventsignup.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {
    // Only actual SPA routes fall back; /api/** retains its JSON 404.
    @GetMapping({"/", "/register", "/login", "/drafts", "/my/participations", "/my/notifications", "/activities/{id}", "/activities/{id}/participation-management", "/activities"})
    public String registrationPage() { return "forward:/index.html"; }
}
