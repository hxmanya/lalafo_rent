package kg.hackbishkek.shortstay.persistence;

import kg.hackbishkek.shortstay.entity.BookingEntity;
import kg.hackbishkek.shortstay.entity.ListingEntity;
import kg.hackbishkek.shortstay.model.Booking;
import kg.hackbishkek.shortstay.model.Listing;
import kg.hackbishkek.shortstay.repository.BookingRepository;
import kg.hackbishkek.shortstay.repository.ListingRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Хранение объявлений и броней в базе (PostgreSQL на Render, H2 на ноутбуке и в тестах). */
@Component
public class JpaStayStore implements StayStore {

    private final ListingRepository listings;
    private final BookingRepository bookings;

    public JpaStayStore(ListingRepository listings, BookingRepository bookings) {
        this.listings = listings;
        this.bookings = bookings;
    }

    @Override
    @Transactional(readOnly = true)
    public List<StoredListing> loadListings() {
        return listings.findAll().stream()
                .sorted(Comparator.comparing(ListingEntity::getId))
                .map(e -> new StoredListing(new Listing(e.getId(), e.getTitle(), e.getDistrict(), e.getRooms(),
                        e.getMaxGuests(), e.getWeekdayPrice(), e.getWeekendPrice(), e.isDocsForAccounting(),
                        e.isWorkspace(), e.getDistanceKm(), e.getWalkMinutes(), e.getHostName(),
                        split(e.getPhotos()), split(e.getAmenities()), e.getOwnerId()),
                        e.getAddress(), e.getHostPhone(), new HashSet<>(e.getBlockedNights())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Booking> loadBookings() {
        return bookings.findAll().stream()
                .sorted(Comparator.comparing(BookingEntity::getCreatedAt))
                .map(e -> new Booking(e.getId(), e.getListingId(), e.getCheckIn(), e.getCheckOut(), e.getNights(),
                        e.getGuests(), e.getGuestName(), e.getGuestPhone(), e.getComment(), e.isNeedDocs(),
                        e.getTotalPrice(), e.getStatus(), e.getCreatedAt(), e.getExpiresAt(), e.getGuestUserId()))
                .toList();
    }

    @Override
    @Transactional
    public void saveListing(Listing l, String address, String hostPhone, Set<LocalDate> blockedNights) {
        ListingEntity e = listings.findById(l.id()).orElseGet(ListingEntity::new);
        e.setId(l.id());
        e.setTitle(l.title());
        e.setDistrict(l.district());
        e.setRooms(l.rooms());
        e.setMaxGuests(l.maxGuests());
        e.setWeekdayPrice(l.weekdayPrice());
        e.setWeekendPrice(l.weekendPrice());
        e.setDocsForAccounting(l.docsForAccounting());
        e.setWorkspace(l.workspace());
        e.setDistanceKm(l.distanceKm());
        e.setWalkMinutes(l.walkMinutes());
        e.setHostName(l.hostName());
        e.setPhotos(String.join("\n", l.photos()));
        e.setAmenities(String.join("\n", l.amenities()));
        e.setOwnerId(l.ownerId());
        e.setAddress(address);
        e.setHostPhone(hostPhone);
        e.getBlockedNights().clear();
        e.getBlockedNights().addAll(blockedNights);
        listings.save(e);
    }

    @Override
    @Transactional
    public void saveBooking(Booking b) {
        BookingEntity e = bookings.findById(b.id()).orElseGet(BookingEntity::new);
        e.setId(b.id());
        e.setListingId(b.listingId());
        e.setCheckIn(b.checkIn());
        e.setCheckOut(b.checkOut());
        e.setNights(b.nights());
        e.setGuests(b.guests());
        e.setGuestName(b.guestName());
        e.setGuestPhone(b.guestPhone());
        e.setComment(b.comment());
        e.setNeedDocs(b.needDocs());
        e.setTotalPrice(b.totalPrice());
        e.setStatus(b.status());
        e.setCreatedAt(b.createdAt());
        e.setExpiresAt(b.expiresAt());
        e.setGuestUserId(b.guestUserId());
        bookings.save(e);
    }

    private static List<String> split(String s) {
        return s == null || s.isEmpty() ? List.of() : Arrays.asList(s.split("\n"));
    }
}
