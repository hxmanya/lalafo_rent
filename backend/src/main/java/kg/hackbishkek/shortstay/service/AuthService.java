
package kg.hackbishkek.shortstay.service;

import kg.hackbishkek.shortstay.dto.AuthResponse;
import kg.hackbishkek.shortstay.dto.LoginRequest;
import kg.hackbishkek.shortstay.dto.RegisterRequest;
import kg.hackbishkek.shortstay.entity.UserEntity;
import kg.hackbishkek.shortstay.repository.UserRepository;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        // Телефон в одном виде (+996XXXXXXXXX): по нему же потом вход и бронь
        String phone = StayService.normalizePhone(request.phone());

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Этот email уже зарегистрирован"
            );
        }

        if (userRepository.existsByPhone(phone)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Этот телефон уже зарегистрирован"
            );
        }

        UserEntity user = UserEntity.create();
        user.setName(request.name().trim());
        user.setEmail(email);
        user.setPhone(phone);
        user.setPasswordHash(passwordEncoder.encode(request.password()));

        UserEntity savedUser = userRepository.save(user);

        String token = jwtService.generateToken(savedUser.getId());

        return createResponse(savedUser, token);
    }

    public AuthResponse login(LoginRequest request) {
        String identifier = request.identifier().trim();

        UserEntity user;

        if (identifier.contains("@")) {
            user = userRepository.findByEmailIgnoreCase(identifier)
                    .orElseThrow(() ->
                            new ResponseStatusException(
                                    HttpStatus.UNAUTHORIZED,
                                    "Неверный email или пароль"
                            ));
        } else {
            String phone;
            try {
                phone = StayService.normalizePhone(identifier);
            } catch (ResponseStatusException e) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Неверный email или пароль");
            }
            user = userRepository.findByPhone(phone)
                    .orElseThrow(() ->
                            new ResponseStatusException(
                                    HttpStatus.UNAUTHORIZED,
                                    "Неверный email или пароль"
                            ));
        }

        if (!passwordEncoder.matches(
                request.password(),
                user.getPasswordHash()
        )) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Неверный email или пароль"
            );        }

        String token = jwtService.generateToken(user.getId());

        return createResponse(user, token);
    }

    /** Данные текущего пользователя по id из токена (для /api/auth/me). */
    public AuthResponse me(Long userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Пользователь не найден"
                ));
        return createResponse(user, null);
    }

    /**
     * Демо-хозяин для 14 готовых объявлений: создаётся при старте, если его ещё нет.
     * Пароль — из настроек (DEMO_HOST_PASSWORD), в коде его нет.
     */
    @Transactional
    public Long ensureDemoHost(String email, String phone, String password) {
        String normEmail = email.trim().toLowerCase(Locale.ROOT);
        String normPhone = StayService.normalizePhone(phone);
        return userRepository.findByEmailIgnoreCase(normEmail)
                .map(u -> {
                    // пароль поменяли в настройках Render — обновим
                    if (!passwordEncoder.matches(password, u.getPasswordHash())) {
                        u.setPasswordHash(passwordEncoder.encode(password));
                    }
                    return u.getId();
                })
                .orElseGet(() -> {
                    UserEntity u = UserEntity.create();
                    u.setName("Демо-хозяин");
                    u.setEmail(normEmail);
                    u.setPhone(normPhone);
                    u.setPasswordHash(passwordEncoder.encode(password));
                    return userRepository.save(u).getId();
                });
    }

    private AuthResponse createResponse(UserEntity user, String token) {
        return new AuthResponse(
                token,
                "Bearer",
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhone()
        );
    }
}
