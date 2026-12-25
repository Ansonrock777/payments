package io.github.ansonrock777.payments.security;

import io.github.ansonrock777.payments.merchant.MerchantRepository;
import io.github.ansonrock777.payments.ratelimit.ShopLimits;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;

/** Two kinds of caller: shops with an API key, and one staff user with HTTP Basic. No sessions, no cookies. */
@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    @Bean
    SecurityFilterChain api(HttpSecurity http, MerchantRepository merchants, ShopLimits limits) throws Exception {
        // No "WWW-Authenticate: Basic" header: it makes a browser remember the login and send it with
        // every request, even ones another site triggers (lesson from Project A).
        AuthenticationEntryPoint unauthorized = (request, response, e) ->
                Problems.write(response, 401, "Unauthorized", "Send an API key, or log in as staff.");
        http.authorizeHttpRequests(auth -> auth.requestMatchers(
                                "/actuator/health", "/error", "/bank/callbacks") // the last one checks a signature
                        .permitAll()
                        .requestMatchers("/admin/**", "/jobs/**")
                        .hasRole("STAFF")
                        .requestMatchers("/payments/**")
                        .hasRole("SHOP")
                        .anyRequest()
                        .authenticated())
                .addFilterBefore(new ApiKeyFilter(merchants, limits), BasicAuthenticationFilter.class)
                .httpBasic(basic -> basic.authenticationEntryPoint(unauthorized))
                .exceptionHandling(e -> e.authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler((request, response, denied) ->
                                Problems.write(response, 403, "Forbidden", "You are not allowed to do this.")))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Nothing is logged in by cookie, so a forged cross-site request carries no login.
                .csrf(csrf -> csrf.disable());
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService staff(
            PasswordEncoder encoder,
            @Value("${payments.staff.username}") String username,
            @Value("${payments.staff.password}") String password) {
        if (password.isBlank()) {
            throw new IllegalStateException("payments.staff.password must be set");
        }
        return new InMemoryUserDetailsManager(User.withUsername(username)
                .password(encoder.encode(password))
                .roles("STAFF")
                .build());
    }
}
