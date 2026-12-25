package io.github.ansonrock777.fakebank;

import io.github.ansonrock777.fakebank.Bank.Request;
import io.github.ansonrock777.fakebank.Bank.Result;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.io.IOException;
import java.time.LocalDate;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** What the payment service calls: do something, or ask what became of a key. */
@RestController
class BankController {

    record Body(
            @NotBlank String paymentReference,
            @Positive long amountPaise,
            String customerToken,
            String bankPaymentId) {}

    private final Bank bank;
    private final Faults faults;
    private final Chaos chaos;
    private final Callbacks callbacks;

    BankController(Bank bank, Faults faults, Chaos chaos, Callbacks callbacks) {
        this.bank = bank;
        this.faults = faults;
        this.chaos = chaos;
        this.callbacks = callbacks;
    }

    /** {@code operation} is authorise, capture, refund or void. */
    @PostMapping("/bank/{operation}")
    Result perform(
            @PathVariable String operation,
            @RequestHeader("Bank-Key") String bankKey,
            @Valid @RequestBody Body body,
            HttpServletResponse response)
            throws IOException, InterruptedException {
        Operation op = parse(operation);
        if ((op == Operation.AUTHORISE) != (body.bankPaymentId() == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "only authorise has no bankPaymentId");
        }
        Request request =
                new Request(body.paymentReference(), body.amountPaise(), body.customerToken(), body.bankPaymentId());
        Fault fault = faults.next(bankKey, op == Operation.AUTHORISE ? body.customerToken() : null);

        if (fault == null) {
            fault = chaos.fault(bankKey);
        }
        if (fault == Fault.TIMEOUT) {
            faults.hang();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        }
        if (fault == Fault.ERROR) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        }
        boolean refuse =
                fault == Fault.REFUSE || (op == Operation.AUTHORISE && "tok_declined".equals(body.customerToken()));
        boolean isNew = bank.find(bankKey).isEmpty();
        Result result = bank.perform(op, bankKey, request, refuse);
        if (isNew) {
            callbacks.send(result, chaos.callbackDelays(bankKey));
        }
        switch (fault) {
            case DO_THEN_TIMEOUT -> {
                faults.hang();
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
            }
            case DO_THEN_CUT -> {
                // Promises 500 bytes, sends a few, and the server then closes the line.
                response.setContentType("application/json");
                response.setContentLength(500);
                response.getOutputStream().print("{\"bankKey\": \"");
                response.flushBuffer();
                return null;
            }
            case DO_THEN_HOLD -> faults.hold(bankKey);
            case null, default -> {}
        }
        return result;
    }

    /** 404 means "never seen", which is not the same as "refused". */
    @GetMapping("/bank/operations/{bankKey}")
    ResponseEntity<Result> status(@PathVariable String bankKey) {
        return ResponseEntity.of(bank.find(bankKey));
    }

    /** {@code day} looks like 2026-12-24. */
    @GetMapping(path = "/bank/statement", produces = "text/csv;charset=UTF-8")
    String statement(@RequestParam LocalDate day) {
        return bank.statement(day);
    }

    private static Operation parse(String name) {
        try {
            return Operation.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }
}
