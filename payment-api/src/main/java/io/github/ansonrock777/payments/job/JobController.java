package io.github.ansonrock777.payments.job;

import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Staff only (SecurityConfig). */
@RestController
class JobController {

    private final JobAdmin admin;

    JobController(JobAdmin admin) {
        this.admin = admin;
    }

    @GetMapping("/jobs/dead")
    List<JobView> dead() {
        return admin.dead();
    }

    @PostMapping("/jobs/{id}/retry")
    JobView retry(Principal staff, @PathVariable long id) {
        return admin.retry(staff.getName(), id);
    }
}
