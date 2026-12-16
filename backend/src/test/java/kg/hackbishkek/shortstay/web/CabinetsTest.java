package kg.hackbishkek.shortstay.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Один аккаунт: гость бронирует только со входом, хозяин управляет только своими объявлениями. */
@SpringBootTest(properties = {"app.demo-host.password=demo-host-test-pass"})
@AutoConfigureMockMvc
class CabinetsTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private String register() throws Exception {
        String u = UUID.randomUUID().toString().substring(0, 8);
        String body = """
                {"name":"Гость %s","email":"%s@example.com","phone":"%s","password":"secret123"}
                """.formatted(u, u, AuthControllerTest.phone());
        String res = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(res).get("token").asText();
    }

    private String demoHost() throws Exception {
        String res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"host@demo.lalafo\",\"password\":\"demo-host-test-pass\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(res).get("token").asText();
    }

    /** Свободная среда подальше в будущем, разная для каждого теста. */
    private LocalDate wed(int weeksAhead) {
        LocalDate d = LocalDate.now().plusDays(7L * weeksAhead);
        while (d.getDayOfWeek() != DayOfWeek.WEDNESDAY) d = d.plusDays(1);
        return d;
    }

    private String bookingBody(long listingId, LocalDate in) {
        return """
                {"listingId":%d,"checkIn":"%s","checkOut":"%s","guests":1}
                """.formatted(listingId, in, in.plusDays(1));
    }

    @Test
    void bookingNeedsLogin() throws Exception {
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(bookingBody(1, wed(5))))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/listings")).andExpect(status().isOk());
    }

    @Test
    void guestBooksWithAccountAndSeesMyBookings_hostConfirms() throws Exception {
        String guest = register();
        String res = mvc.perform(post("/api/bookings").header("Authorization", guest)
                        .contentType(MediaType.APPLICATION_JSON).content(bookingBody(2, wed(6))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.guestName").exists())
                .andReturn().getResponse().getContentAsString();
        String code = json.readTree(res).get("id").asText();

        mvc.perform(get("/api/me/bookings").header("Authorization", guest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(code));

        // чужой пользователь не видит и не подтверждает
        String stranger = register();
        mvc.perform(get("/api/bookings/" + code).header("Authorization", stranger)).andExpect(status().isForbidden());
        mvc.perform(post("/api/host/bookings/" + code + "/confirm").header("Authorization", stranger))
                .andExpect(status().isForbidden());

        // демо-хозяин владеет объявлением 2 — подтверждает
        String host = demoHost();
        mvc.perform(get("/api/host/bookings").header("Authorization", host))
                .andExpect(status().isOk());
        mvc.perform(post("/api/host/bookings/" + code + "/confirm").header("Authorization", host))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        mvc.perform(get("/api/bookings/" + code).header("Authorization", guest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.address").isNotEmpty());
    }

    @Test
    void anyoneBecomesHostByAddingListing() throws Exception {
        String me = register();
        String body = """
                {"title":"1 комната, Тестовый район","district":"Центр","weekdayPrice":2500,
                 "address":"ул. Тестовая 1, кв. 1","workspace":true}
                """;
        String res = mvc.perform(post("/api/host/listings").header("Authorization", me)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.weekendPrice").value(2500))
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(res).get("id").asLong();

        mvc.perform(get("/api/host/listings").header("Authorization", me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id));
        mvc.perform(get("/api/listings/" + id)).andExpect(status().isOk());

        // своё — меняю, чужое (демо №1) — нельзя
        mvc.perform(put("/api/host/listings/" + id + "/prices").header("Authorization", me)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"weekdayPrice\":2700}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/host/listings/1/prices").header("Authorization", me)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"weekdayPrice\":2700}"))
                .andExpect(status().isForbidden());

        // своё объявление бронировать нельзя
        mvc.perform(post("/api/bookings").header("Authorization", me)
                        .contentType(MediaType.APPLICATION_JSON).content(bookingBody(id, wed(7))))
                .andExpect(status().isBadRequest());
    }
}
