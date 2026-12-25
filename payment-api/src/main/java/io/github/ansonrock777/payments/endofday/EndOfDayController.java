package io.github.ansonrock777.payments.endofday;

import io.github.ansonrock777.payments.endofday.BankDays.BankDay;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Staff only (SecurityConfig). */
@RestController
class EndOfDayController {

    private final EndOfDay endOfDay;
    private final BankDays days;

    EndOfDayController(EndOfDay endOfDay, BankDays days) {
        this.endOfDay = endOfDay;
        this.days = days;
    }

    @GetMapping("/admin/bank-days")
    List<BankDay> newest() {
        return days.newest();
    }

    /** {@code day} looks like 2026-12-24. */
    @PostMapping("/admin/bank-days/{day}")
    BankDay start(Principal staff, @PathVariable LocalDate day) {
        return endOfDay.start(staff.getName(), day);
    }
}
