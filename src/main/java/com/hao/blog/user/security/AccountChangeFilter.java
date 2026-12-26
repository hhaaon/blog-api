package com.hao.blog.user.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Ends a session when its account has changed since the sign-in. A new password
 * or role then applies to every open session at once.
 */
public class AccountChangeFilter extends OncePerRequestFilter {

    private final DatabaseUserDetailsService userDetailsService;

    public AccountChangeFilter(DatabaseUserDetailsService userDetailsService) {
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain
    ) throws ServletException, IOException {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication != null
                && authentication.getPrincipal() instanceof AuthenticatedUser user
                && !userDetailsService.isUpToDate(user)) {

            request.getSession().invalidate();
            SecurityContextHolder.clearContext();
        }

        chain.doFilter(request, response);
    }
}
