package kg.hackbishkek.shortstay.web;

import jakarta.validation.Valid;
import kg.hackbishkek.shortstay.dto.AuthResponse;
import kg.hackbishkek.shortstay.dto.LoginRequest;
import kg.hackbishkek.shortstay.dto.RegisterRequest;
import kg.hackbishkek.shortstay.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Регистрация и вход.
 * POST /api/auth/register {name, email, phone, password} → 201 {token, ...}
 * POST /api/auth/login    {identifier (email или телефон), password} → 200 {token, ...}
 * GET  /api/auth/me       заголовок Authorization: Bearer <token> → 200 данные пользователя
 */
@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "*")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @GetMapping("/me")
    public AuthResponse me(@AuthenticationPrincipal Long userId) {
        return authService.me(userId);
    }

    /** Ошибка валидации → 400 {"message": "Некорректный email"}, как остальные ошибки для фронта. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> invalid(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(f -> f.getDefaultMessage())
                .orElse("Проверьте поля формы");
        return ResponseEntity.badRequest().body(Map.of("status", 400, "message", message));
    }
}
