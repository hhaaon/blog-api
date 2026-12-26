package com.hao.blog.user.api;

import com.hao.blog.config.AuthProperties;
import com.hao.blog.user.application.InvalidCredentialsException;
import com.hao.blog.user.application.PasswordService;
import com.hao.blog.user.application.RegistrationClosedException;
import com.hao.blog.user.application.RegistrationService;
import com.hao.blog.user.domain.User;
import com.hao.blog.user.security.AttemptLimiter;
import com.hao.blog.user.security.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Signing out is POST /auth/logout, which SecurityConfig sets up. */
@RestController
@EnableConfigurationProperties(AuthProperties.class)
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final RegistrationService registrationService;
    private final PasswordService passwordService;
    private final AttemptLimiter attemptLimiter;
    private final AuthProperties properties;

    public AuthController(
            AuthenticationManager authenticationManager,
            SecurityContextRepository securityContextRepository,
            SessionAuthenticationStrategy sessionAuthenticationStrategy,
            RegistrationService registrationService,
            PasswordService passwordService,
            AttemptLimiter attemptLimiter,
            AuthProperties properties
    ) {
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.registrationService = registrationService;
        this.passwordService = passwordService;
        this.attemptLimiter = attemptLimiter;
        this.properties = properties;
    }

    @GetMapping("/auth/csrf")
    public CsrfResponse csrf(
            CsrfToken csrfToken
    ) {
        return new CsrfResponse(
                csrfToken.getToken(),
                csrfToken.getHeaderName()
        );
    }

    @PostMapping("/auth/register")
    public ResponseEntity<RegisterResponse> register(
            @Valid @RequestBody RegisterRequest registerRequest,
            HttpServletRequest request
    ) {
        if (!properties.registrationEnabled()) {
            throw new RegistrationClosedException();
        }

        attemptLimiter.acquire(request.getRemoteAddr());

        User registeredUser =
                registrationService.register(
                        registerRequest.email(),
                        registerRequest.password()
                );

        RegisterResponse response =
                new RegisterResponse(
                        registeredUser.id(),
                        registeredUser.email(),
                        registeredUser.role()
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @PostMapping("/auth/login")
    public ResponseEntity<Void> login(
            @Valid @RequestBody LoginRequest loginRequest,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        attemptLimiter.acquire(request.getRemoteAddr());

        Authentication authentication;

        try {
            authentication =
                    authenticationManager.authenticate(
                            UsernamePasswordAuthenticationToken.unauthenticated(
                                    loginRequest.email(),
                                    loginRequest.password()
                            )
                    );

        } catch (BadCredentialsException exception) {
            throw new InvalidCredentialsException();
        }

        attemptLimiter.release(request.getRemoteAddr());

        startSession(authentication, request, response);

        return ResponseEntity
                .noContent()
                .build();
    }

    @GetMapping("/auth/me")
    public ResponseEntity<MeResponse> me(
            @AuthenticationPrincipal
            AuthenticatedUser principal
    ) {
        MeResponse response =
                new MeResponse(
                        principal.id(),
                        principal.getUsername(),
                        principal.role()
                );

        return ResponseEntity.ok(
                response
        );
    }

    /**
     * Signs out every other session: AccountChangeFilter sees that they still
     * hold the old password.
     */
    @PutMapping("/auth/password")
    public ResponseEntity<Void> changePassword(
            @Valid @RequestBody ChangePasswordRequest passwordRequest,
            @AuthenticationPrincipal AuthenticatedUser principal,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        attemptLimiter.acquire(request.getRemoteAddr());

        AuthenticatedUser user = AuthenticatedUser.of(
                passwordService.changePassword(
                        principal.getUsername(),
                        passwordRequest.currentPassword(),
                        passwordRequest.newPassword()
                )
        );

        attemptLimiter.release(request.getRemoteAddr());

        startSession(
                UsernamePasswordAuthenticationToken.authenticated(
                        user,
                        null,
                        user.getAuthorities()
                ),
                request,
                response
        );

        return ResponseEntity
                .noContent()
                .build();
    }

    private void startSession(
            Authentication authentication,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        sessionAuthenticationStrategy.onAuthentication(
                authentication,
                request,
                response
        );

        SecurityContext securityContext =
                SecurityContextHolder
                        .createEmptyContext();

        securityContext.setAuthentication(
                authentication
        );

        SecurityContextHolder.setContext(
                securityContext
        );

        securityContextRepository.saveContext(
                securityContext,
                request,
                response
        );
    }
}
