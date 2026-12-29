package com.oneeone.intent.user;

import com.oneeone.intent.security.JwtService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.oneeone.intent.user.AuthModels.AuthResponse;
import static com.oneeone.intent.user.AuthModels.LoginRequest;
import static com.oneeone.intent.user.AuthModels.RegisterRequest;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String username = request.username().trim();
        if (userRepository.existsByUsername(username)) {
            throw new UserAlreadyExistsException(username);
        }
        User user = new User(username, passwordEncoder.encode(request.password()), Role.USER);
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            // 并发注册竞争：existsByUsername 检查通过后，由数据库唯一约束兜底，
            // 将唯一约束冲突映射为 409 USER_ALREADY_EXISTS，而不是 500。
            throw new UserAlreadyExistsException(username);
        }
        return authResponse(user);
    }

    public AuthResponse login(LoginRequest request) {
        String username = request.username().trim();
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, request.password())
            );
        } catch (BadCredentialsException ex) {
            throw new InvalidCredentialsException();
        }
        User user = userRepository.findByUsername(username)
                .orElseThrow(InvalidCredentialsException::new);
        return authResponse(user);
    }

    private AuthResponse authResponse(User user) {
        String token = jwtService.generateToken(user);
        return new AuthResponse(
                token,
                "Bearer",
                jwtService.expirationMs() / 1000,
                user.getUsername(),
                user.getRole().name()
        );
    }
}
