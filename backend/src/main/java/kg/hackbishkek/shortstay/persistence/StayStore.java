package kg.hackbishkek.shortstay.persistence;

import kg.hackbishkek.shortstay.model.Booking;
import kg.hackbishkek.shortstay.model.Listing;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Где хранятся объявления и брони. StayService держит всё в памяти для скорости,
 * а каждое изменение сразу пишет сюда; при старте загружает отсюда.
 */
public interface StayStore {

    /** Объявление со скрытыми полями и закрытыми ночами. */
    record StoredListing(Listing listing, String address, String hostPhone, Set<LocalDate> blockedNights) {
    }

    List<StoredListing> loadListings();

    List<Booking> loadBookings();

    void saveListing(Listing listing, String address, String hostPhone, Set<LocalDate> blockedNights);

    void saveBooking(Booking booking);

    /** Для юнит-тестов: ничего не хранит. */
    StayStore NONE = new StayStore() {
        public List<StoredListing> loadListings() { return List.of(); }
        public List<Booking> loadBookings() { return List.of(); }
        public void saveListing(Listing l, String a, String p, Set<LocalDate> b) { }
        public void saveBooking(Booking b) { }
    };
}
