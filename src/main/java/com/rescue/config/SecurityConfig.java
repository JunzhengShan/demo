package com.rescue.config;

import com.rescue.mapper.SystemMapper;
import com.rescue.security.SessionFilter;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.NullSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }

    @Bean
    HttpSessionCsrfTokenRepository csrfRepository() { return new HttpSessionCsrfTokenRepository(); }

    @Bean
    SecurityFilterChain security(HttpSecurity http, SystemMapper mapper, HttpSessionCsrfTokenRepository csrf)
            throws Exception {
        http.securityContext(c -> c.securityContextRepository(new NullSecurityContextRepository()))
            .requestCache(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .csrf(c -> c.csrfTokenRepository(csrf))
            .headers(h -> h.contentSecurityPolicy(c -> c.policyDirectives(
                    "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self'; object-src 'none'; "
                    + "base-uri 'self'; frame-ancestors 'none'; form-action 'self'")))
            .exceptionHandling(e -> e.authenticationEntryPoint((req,res,ex) -> {
                if (!req.getServletPath().startsWith("/api/")) res.sendRedirect("/login.html");
                else json(res, 401, "UNAUTHENTICATED", "请先登录");
            }).accessDeniedHandler((req,res,ex) -> {
                if (ex instanceof CsrfException) json(res, 403, "CSRF", "安全令牌无效，请刷新页面重试");
                else if (req.getServletPath().startsWith("/api/")) json(res, 403, "FORBIDDEN", "当前账号无权执行此操作");
                else res.sendError(403);
            }))
            .addFilterBefore(new SessionFilter(mapper), AnonymousAuthenticationFilter.class)
            .authorizeHttpRequests(r -> r
                .requestMatchers(HttpMethod.GET, "/", "/index.html", "/login.html", "/register.html",
                        "/notices.html", "/notice.html", "/animals.html", "/animal.html", "/donation.html", "/donation-public.html", "/assets/**", "/favicon.ico", "/error",
                        "/api/auth/csrf", "/api/auth/session", "/api/public/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                .requestMatchers("/backups.html").hasAuthority("system:backup:manage")
                .requestMatchers("/admin.html", "/service-admin.html", "/stock-admin.html", "/reminders.html", "/operations.html", "/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/donation-admin.html").hasRole("ADMIN")
                .requestMatchers("/donation-staff.html","/api/donation/inbound/**").hasAnyRole("ADMIN","VOLUNTEER")
                .requestMatchers("/my-donations.html").authenticated()
                .requestMatchers("/adoption-admin.html").hasRole("ADMIN")
                .requestMatchers("/adoption-tasks.html","/api/adoption/tasks/**").hasAnyRole("ADMIN","VOLUNTEER")
                .requestMatchers("/inventory.html","/api/inventory/**").hasAnyRole("ADMIN","VOLUNTEER")
                .requestMatchers("/api/workbench/admin").hasRole("ADMIN")
                .requestMatchers("/api/workbench/volunteer").hasRole("VOLUNTEER")
                .requestMatchers("/volunteer.html", "/service.html", "/api/volunteer/**").hasRole("VOLUNTEER")
                .requestMatchers("/animal-work.html", "/api/staff/animals/**").hasAnyRole("ADMIN","VOLUNTEER")
                .requestMatchers("/volunteer-application.html").hasAnyAuthority("volunteer:apply","ROLE_VOLUNTEER")
                .requestMatchers("/profile.html", "/identity.html", "/adoption.html", "/api/me/**", "/api/auth/logout").authenticated()
                .anyRequest().denyAll());
        return http.build();
    }

    private static void json(HttpServletResponse response, int status, String code, String message)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + message + "\",\"data\":null}");
    }
}
