package kg.hackbishkek.shortstay.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Регистрация и вход на временной базе H2 (PostgreSQL не нужен). Запуск: cd backend && mvn test */
@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private String uniq() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    /** Случайный кыргызский номер: 0700XXXXXX. */
    static String phone() {
        return "0700" + String.format("%06d", (int) (Math.random() * 1_000_000));
    }

    private String registerBody(String email, String phone, String password) {
        return """
                {"name":"Гость","email":"%s","phone":"%s","password":"%s"}
                """.formatted(email, phone, password);
    }

    private String loginBody(String identifier, String password) {
        return """
                {"identifier":"%s","password":"%s"}
                """.formatted(identifier, password);
    }

    @Test
    void registerThenLoginByEmailAndPhoneThenMe() throws Exception {
        String u = uniq();
        String email = "guest" + u + "@example.com";
        String phone = phone();

        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(email, phone, "secret123")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.email").value(email));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(phone, "secret123")))
                .andExpect(status().isOk());

        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email.toUpperCase(), "secret123")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String token = json.readTree(body).get("token").asText();

        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void duplicateEmailIs409() throws Exception {
        String u = uniq();
        String email = "dup" + u + "@example.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(email, phone(), "secret123")))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(email, phone(), "secret123")))
                .andExpect(status().isConflict());
    }

    @Test
    void wrongPasswordIs401() throws Exception {
        String u = uniq();
        String email = "wp" + u + "@example.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(email, phone(), "secret123")))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(email, "wrong-pass")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shortPasswordIs400WithMessage() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody("short" + uniq() + "@example.com", phone(), "123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Пароль должен содержать от 8 до 72 символов"));
    }

    @Test
    void meWithoutTokenIs401() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer garbage"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void oldApiStillOpenWithoutLogin() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk());
        mvc.perform(get("/api/listings")).andExpect(status().isOk());
    }
}
