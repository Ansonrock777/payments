package io.github.ansonrock777.payments.security;

import io.github.ansonrock777.payments.common.Crypto;
import io.github.ansonrock777.payments.merchant.Merchant;
import io.github.ansonrock777.payments.merchant.MerchantRepository;
import io.github.ansonrock777.payments.ratelimit.ShopLimits;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Turns {@code Authorization: Bearer <api key>} into a logged-in shop. Made in SecurityConfig, not a bean. */
class ApiKeyFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyFilter.class);
    private static final String BEARER = "Bearer ";

    private final MerchantRepository merchants;
    private final ShopLimits limits;

    ApiKeyFilter(MerchantRepository merchants, ShopLimits limits) {
        this.merchants = merchants;
        this.limits = limits;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            chain.doFilter(request, response);
            return;
        }
        Optional<Merchant> merchant;
        try {
            merchant = merchants.findByApiKeyHash(
                    Crypto.sha256Hex(header.substring(BEARER.length()).trim()));
        } catch (DataAccessException e) {
            // Not a 401: the key may be fine, we just could not check it.
            log.error("API key check failed", e);
            response.setHeader(HttpHeaders.RETRY_AFTER, "1");
            Problems.write(response, 503, "Busy", "The API key could not be checked and nothing was saved. Try again.");
            return;
        }
        if (merchant.isEmpty()) {
            Problems.write(response, 401, "Unauthorized", "The API key is not valid.");
            return;
        }
        long wait = limits.tryTake(merchant.get().id());
        if (wait > 0) {
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(wait));
            Problems.write(response, 429, "Too many requests", "Nothing was saved. Wait, then send it again.");
            return;
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                merchant.get(), null, List.of(new SimpleGrantedAuthority("ROLE_SHOP"))));
        SecurityContextHolder.setContext(context);
        chain.doFilter(request, response);
    }
}
