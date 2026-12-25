package io.github.ansonrock777.payments.security;

import io.github.ansonrock777.payments.merchant.MerchantRepository;
import io.github.ansonrock777.payments.ratelimit.ShopLimits;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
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
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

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
                                "/actuator/health",
                                "/error",
                                "/bank/callbacks", // checks a signature
                                "/v3/api-docs/**", // the description of the API, no data
                                "/swagger-ui/**")
                        .permitAll()
                        .requestMatchers("/admin/**", "/jobs/**")
                        .hasRole("STAFF")
                        .requestMatchers("/payments/**")
                        .hasRole("SHOP")
                        .anyRequest()
                        .authenticated())
                .addFilterBefore(new ApiKeyFilter(merchants, limits), BasicAuthenticationFilter.class)
                .cors(Customizer.withDefaults())
                .httpBasic(basic -> basic.authenticationEntryPoint(unauthorized))
                .exceptionHandling(e -> e.authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler((request, response, denied) ->
                                Problems.write(response, 403, "Forbidden", "You are not allowed to do this.")))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Nothing is logged in by cookie, so a forged cross-site request carries no login.
                .csrf(csrf -> csrf.disable());
        return http.build();
    }

    /**
     * The console runs at another address, so the browser asks us if it may call. Only the staff part: an API
     * key belongs on a shop's server, never in a web page. The console sends the login itself, no cookies.
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${payments.console.origin}") String console) {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of(console));
        cors.setAllowedMethods(List.of("GET", "POST"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cors.setMaxAge(3600L);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/admin/**", cors);
        source.registerCorsConfiguration("/jobs/**", cors);
        return source;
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
