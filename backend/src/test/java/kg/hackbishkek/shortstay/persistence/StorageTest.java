package kg.hackbishkek.shortstay.persistence;

import kg.hackbishkek.shortstay.model.Booking;
import kg.hackbishkek.shortstay.model.BookingRequest;
import kg.hackbishkek.shortstay.model.BookingStatus;
import kg.hackbishkek.shortstay.model.Listing;
import kg.hackbishkek.shortstay.model.NewListingRequest;
import kg.hackbishkek.shortstay.service.LogNotifier;
import kg.hackbishkek.shortstay.service.StayService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** «Перезапуск сервера»: новый StayService читает из той же базы — объявления, брони и закрытые даты на месте. */
@SpringBootTest
class StorageTest {

    @Autowired StayService service;
    @Autowired StayStore store;

    @Test
    void listingsBookingsAndBlockedNightsSurviveRestart() {
        long owner = 900L, guest = 901L;
        Listing mine = service.createListing(owner, "Хозяин", "0700111222", new NewListingRequest(
                "Квартира для проверки базы", "Центр", 1, 2, 2600, 3000, true, false,
                1.0, 10, "ул. Проверочная 5", null, List.of(), List.of()));

        LocalDate in = LocalDate.now(StayService.BISHKEK).plusDays(60);
        while (in.getDayOfWeek() != DayOfWeek.MONDAY) in = in.plusDays(1);
        Booking b = service.createBooking(new BookingRequest(mine.id(), in, in.plusDays(2), 1, null, null, null, false),
                guest, "Гость", "0700333444");
        service.confirm(b.id(), owner);
        service.block(mine.id(), owner, in.plusDays(5), in.plusDays(6));
        service.updatePrices(mine.id(), owner, 2800, null);

        // как будто сервер перезапустили
        StayService restarted = new StayService(new LogNotifier(), 60, store);

        Listing again = restarted.listing(mine.id());
        assertEquals("Квартира для проверки базы", again.title());
        assertEquals(2800, again.weekdayPrice());
        assertEquals(owner, again.ownerId());
        assertEquals(BookingStatus.CONFIRMED, restarted.view(b.id(), guest).status());
        assertEquals("ул. Проверочная 5", restarted.view(b.id(), guest).address());
        assertFalse(restarted.quote(mine.id(), in.plusDays(5), in.plusDays(6)).available()); // закрытая ночь
        assertFalse(restarted.quote(mine.id(), in, in.plusDays(1)).available());             // ночь под бронью
        assertEquals(1, restarted.myListings(owner).size());
        assertNotNull(restarted.listing(14));                                                   // демо на месте
    }
}
