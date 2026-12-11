package com.rescue.security;

import com.rescue.entity.Rows;
import com.rescue.mapper.SystemMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.ArrayList;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class SessionFilter extends OncePerRequestFilter {
    public static final String SESSION_KEY = "rescue.account";
    public record Credential(long userId, long version) {}
    private final SystemMapper mapper;

    public SessionFilter(SystemMapper mapper) { this.mapper = mapper; }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getServletPath().startsWith("/api/")
                && !request.getServletPath().equals("/admin.html")
                && !request.getServletPath().equals("/volunteer.html")
                && !request.getServletPath().equals("/volunteer-application.html")
                && !request.getServletPath().equals("/animal-work.html")
                && !request.getServletPath().equals("/adoption.html")
                && !request.getServletPath().equals("/adoption-tasks.html")
                && !request.getServletPath().equals("/adoption-admin.html")
                && !request.getServletPath().equals("/inventory.html")
                && !request.getServletPath().equals("/my-donations.html")
                && !request.getServletPath().equals("/donation-admin.html")
                && !request.getServletPath().equals("/donation-staff.html")
                && !request.getServletPath().equals("/service-admin.html")
                && !request.getServletPath().equals("/service.html")
                && !request.getServletPath().equals("/stock-admin.html")
                && !request.getServletPath().equals("/reminders.html")
                && !request.getServletPath().equals("/operations.html")
                && !request.getServletPath().equals("/backups.html")
                && !request.getServletPath().equals("/profile.html")
                && !request.getServletPath().equals("/identity.html");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpSession session = request.getSession(false);
        if (session != null) {
            try {
                if (session.getAttribute(SESSION_KEY) instanceof Credential credential) {
                    Rows.LoginState state = mapper.loginState(credential.userId());
                    if (state == null || state.status() == 0 || state.sessionVersion() != credential.version()) {
                        session.invalidate();
                    } else {
                        Principal principal = Principal.of(state, mapper.authorities(state.id()));
                        var granted = new ArrayList<SimpleGrantedAuthority>();
                        principal.roles().forEach(role -> granted.add(new SimpleGrantedAuthority("ROLE_" + role)));
                        principal.permissions().forEach(permission -> granted.add(new SimpleGrantedAuthority(permission)));
                        var context = SecurityContextHolder.createEmptyContext();
                        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, granted));
                        SecurityContextHolder.setContext(context);
                    }
                }
            } catch (IllegalStateException ignored) {
                // A concurrent logout may invalidate the Servlet session between lookup and access.
            } catch (DataAccessException failure) {
                response.setStatus(503);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"code\":\"UNAVAILABLE\",\"message\":\"暂时无法核验会话\",\"data\":null}");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
