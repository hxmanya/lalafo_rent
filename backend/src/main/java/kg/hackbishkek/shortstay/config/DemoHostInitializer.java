package kg.hackbishkek.shortstay.config;

import kg.hackbishkek.shortstay.service.AuthService;
import kg.hackbishkek.shortstay.service.StayService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * При старте: создаём (или находим) аккаунт демо-хозяина и отдаём ему 14 готовых объявлений.
 * На Render задать DEMO_HOST_PASSWORD. Не задан — случайный пароль, печатается в лог (для ноутбука).
 */
@Component
public class DemoHostInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoHostInitializer.class);

    private final AuthService authService;
    private final StayService stayService;
    private final String email;
    private final String phone;
    private final String password;

    public DemoHostInitializer(AuthService authService, StayService stayService,
                               @Value("${app.demo-host.email:host@demo.lalafo}") String email,
                               @Value("${app.demo-host.phone:+996700000000}") String phone,
                               @Value("${app.demo-host.password:}") String password) {
        this.authService = authService;
        this.stayService = stayService;
        this.email = email;
        this.phone = phone;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        String pass = password;
        if (pass == null || pass.isBlank()) {
            pass = UUID.randomUUID().toString().substring(0, 12);
            log.warn("DEMO_HOST_PASSWORD не задан. Демо-хозяин: {} / пароль на этот запуск: {}", email, pass);
        }
        try {
            Long hostId = authService.ensureDemoHost(email, phone, pass);
            stayService.assignSeedOwner(hostId);
            log.info("Демо-хозяин {} (id {}) владеет готовыми объявлениями", email, hostId);
        } catch (RuntimeException e) {
            // не роняем сервер из-за демо-хозяина (например, его телефон уже занят)
            log.error("Не удалось создать демо-хозяина: {}", e.getMessage());
        }
    }
}
