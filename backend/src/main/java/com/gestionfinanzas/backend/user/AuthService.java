package com.gestionfinanzas.backend.user;

import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository repository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository repository, PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public AuthDtos.UserResponse register(AuthDtos.RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (repository.existsByEmailIgnoreCase(email)) {
            throw new EmailAlreadyRegisteredException();
        }
        User user = new User(request.name().trim(), email, passwordEncoder.encode(request.password()));
        return AuthDtos.UserResponse.from(repository.save(user));
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserResponse login(AuthDtos.LoginRequest request) {
        User user = repository.findByEmailIgnoreCase(request.email().trim())
                .filter(item -> passwordEncoder.matches(request.password(), item.getPasswordHash()))
                .orElseThrow(InvalidCredentialsException::new);
        return AuthDtos.UserResponse.from(user);
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserResponse findUser(UUID userId) {
        return repository.findById(userId)
                .map(AuthDtos.UserResponse::from)
                .orElseThrow(InvalidCredentialsException::new);
    }
}
