package io.github.ansonrock777.payments.merchant;

import io.github.ansonrock777.payments.merchant.MerchantService.NewMerchant;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Staff only (SecurityConfig). A shop that could set its own webhook URL could aim us at our own network. */
@RestController
class MerchantController {

    record CreateMerchant(
            @NotBlank @Size(max = 100) @Pattern(regexp = "\\P{Cntrl}*", message = "must not contain control characters")
            String name,

            @Size(max = 500)
            @Pattern(regexp = "https?://[^\\s\\p{Cntrl}]+", message = "must be an http or https address")
            String webhookUrl,

            @NotNull @Positive Long ledgerAccountId) {}

    private final MerchantService merchants;

    MerchantController(MerchantService merchants) {
        this.merchants = merchants;
    }

    @PostMapping("/admin/merchants")
    @ResponseStatus(HttpStatus.CREATED)
    NewMerchant create(Principal staff, @Valid @RequestBody CreateMerchant request) {
        return merchants.create(staff.getName(), request.name(), request.webhookUrl(), request.ledgerAccountId());
    }

    record NewApiKey(String apiKey) {}

    record NewSigningSecret(String signingSecret) {}

    @PostMapping("/admin/merchants/{id}/api-key")
    NewApiKey replaceApiKey(Principal staff, @PathVariable long id) {
        return new NewApiKey(merchants.replaceApiKey(staff.getName(), id));
    }

    @PostMapping("/admin/merchants/{id}/signing-secret")
    NewSigningSecret replaceSigningSecret(Principal staff, @PathVariable long id) {
        return new NewSigningSecret(merchants.replaceSigningSecret(staff.getName(), id));
    }
}
