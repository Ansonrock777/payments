package io.github.ansonrock777.fakebank;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** For tests and the demo only: order a fault, let a held answer go, and count what really happened. */
@RestController
class TestController {

    private final Bank bank;
    private final Faults faults;

    TestController(Bank bank, Faults faults) {
        this.bank = bank;
        this.faults = faults;
    }

    @PostMapping("/test/faults/{bankKey}/{fault}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void plan(@PathVariable String bankKey, @PathVariable Fault fault) {
        faults.plan(bankKey, fault);
    }

    @PostMapping("/test/release/{bankKey}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void release(@PathVariable String bankKey) {
        faults.release(bankKey);
    }

    @GetMapping("/test/counts/{paymentReference}")
    Bank.Counts counts(@PathVariable String paymentReference) {
        return bank.counts(paymentReference);
    }
}
