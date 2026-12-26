package com.hao.blog.user.application;

import com.hao.blog.user.domain.User;
import com.hao.blog.user.domain.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PasswordService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public PasswordService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** Asks for the current password, so an unattended session is not enough. */
    @Transactional
    public User changePassword(
            String email,
            String currentPassword,
            String newPassword
    ) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(WrongPasswordException::new);

        if (!passwordEncoder.matches(currentPassword, user.passwordHash())) {
            throw new WrongPasswordException();
        }

        return userRepository.updatePassword(
                user.id(),
                passwordEncoder.encode(newPassword)
        );
    }
}
