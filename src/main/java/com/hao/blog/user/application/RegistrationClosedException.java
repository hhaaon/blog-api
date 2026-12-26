package com.hao.blog.user.application;

public class RegistrationClosedException extends RuntimeException {

    public RegistrationClosedException() {
        super("Registration is closed");
    }
}
