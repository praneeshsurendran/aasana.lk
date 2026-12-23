package lk.aasana.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.regex.Pattern;

final class DevAuthenticationFilter extends OncePerRequestFilter {
    private static final Pattern USER_ID = Pattern.compile("[A-Za-z0-9@._-]{1,255}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String user = request.getHeader("X-Dev-User");
        if (SecurityContextHolder.getContext().getAuthentication() == null
                && user != null && USER_ID.matcher(user).matches()) {
            String roles = request.getHeader("X-Dev-Roles");
            List<String> requestedRoles = roles == null ? List.of() : List.of(roles.split(","));
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    user, null, AasanaSecurity.authorities(requestedRoles)));
            SecurityContextHolder.setContext(context);
        }
        chain.doFilter(request, response);
    }
}
