package io.github.ansonrock777.fakebank;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
    private final Callbacks callbacks;

    TestController(Bank bank, Faults faults, Callbacks callbacks) {
        this.bank = bank;
        this.faults = faults;
        this.callbacks = callbacks;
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

    /** The signed message for this result, so a test can deliver it when and as often as it wants. */
    @GetMapping("/test/callbacks/{bankKey}")
    ResponseEntity<Callbacks.Signed> callback(@PathVariable String bankKey) {
        return ResponseEntity.of(bank.find(bankKey).map(callbacks::sign));
    }

    @GetMapping("/test/counts/{paymentReference}")
    Bank.Counts counts(@PathVariable String paymentReference) {
        return bank.counts(paymentReference);
    }
}
