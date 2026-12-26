package com.hao.blog.user.domain;

import java.util.Optional;

public interface UserRepository {

    User save(User user);

    Optional<User> findByEmail(String email);

    User updatePassword(Long id, String passwordHash);
}
