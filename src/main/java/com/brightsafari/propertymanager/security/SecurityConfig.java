package com.brightsafari.propertymanager.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.header.writers.CrossOriginOpenerPolicyHeaderWriter.CrossOriginOpenerPolicy;

import com.brightsafari.propertymanager.account.LandlordPrincipal;

import jakarta.servlet.http.HttpServletResponse;

/**
 * Public: landing, sign-in/up, the dashboard design preview and the FAQ API.
 * Everything else requires a signed-in landlord whose email is verified; before that, only /verify.
 * /admin needs the ADMIN role too. Suspended accounts can't sign in and are signed out on their next click.
 * Repeated wrong passwords lock sign-in for a while (see {@link LoginAttempts}). Admins also enter a code emailed
 * at each sign-in before anything opens.
 */
@Configuration
public class SecurityConfig {

    private static final String[] PUBLIC_PATHS = {
            "/", "/language", "/login", "/signup", "/forgot", "/forgot/**", "/privacy", "/terms",
            "/demo/**", "/api/support/**",
            "/css/**", "/js/**", "/img/**", "/favicon.svg", "/actuator/health", "/error"
    };

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JdbcTemplate jdbc, LoginAttempts attempts)
            throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_PATHS).permitAll()
                        .requestMatchers("/verify", "/verify/**", "/signin-code", "/signin-code/**").authenticated()
                        .requestMatchers("/admin", "/admin/**").hasRole("ADMIN")
                        .anyRequest().hasRole("LANDLORD"))
                .addFilterBefore(new SessionCheckFilter(jdbc), AuthorizationFilter.class)
                .addFilterBefore(new LoginThrottleFilter(attempts), UsernamePasswordAuthenticationFilter.class)
                // A signed-in landlord who hasn't entered their email code yet is sent to the code page.
                .exceptionHandling(ex -> ex.accessDeniedHandler((request, response, denied) -> {
                    var auth = SecurityContextHolder.getContext().getAuthentication();
                    if (auth != null && auth.getPrincipal() instanceof LandlordPrincipal p && !p.verified()) {
                        response.sendRedirect(request.getContextPath() + "/verify");
                    } else if (auth != null && auth.getPrincipal() instanceof LandlordPrincipal p && p.needsSecondStep()) {
                        response.sendRedirect(request.getContextPath() + "/signin-code"); // admin two-step sign-in
                    } else {
                        response.sendError(HttpServletResponse.SC_FORBIDDEN);
                    }
                }))
                .formLogin(form -> form
                        .loginPage("/login")
                        .usernameParameter("email")
                        .defaultSuccessUrl("/dashboard", true)
                        // A suspended account gets its own message; anything else is "wrong email or password".
                        // Every failure counts towards the temporary lock.
                        .failureHandler((request, response, e) -> {
                            attempts.failed(request.getParameter("email"), request.getRemoteAddr());
                            response.sendRedirect(request.getContextPath()
                                    + (e instanceof LockedException ? "/login?suspended" : "/login?error"));
                        })
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/login?logout")
                        .deleteCookies("JSESSIONID"))
                .sessionManagement(session -> session.sessionFixation(fixation -> fixation.changeSessionId()))
                // Browser protections. HSTS is only sent over HTTPS (production).
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; style-src 'self' https://fonts.googleapis.com; "
                                        + "font-src https://fonts.gstatic.com; img-src 'self' data:; "
                                        + "form-action 'self'; frame-ancestors 'none'; base-uri 'self'; "
                                        + "object-src 'none'"))
                        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31_536_000))
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .crossOriginOpenerPolicy(coop -> coop.policy(CrossOriginOpenerPolicy.SAME_ORIGIN))
                        .addHeaderWriter(new StaticHeadersWriter("Permissions-Policy",
                                "camera=(), microphone=(), geolocation=(), payment=(), usb=(), interest-cohort=()")));
        return http.build();
    }

    /** BCrypt by default, with a {bcrypt} prefix so the algorithm can be upgraded later. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
