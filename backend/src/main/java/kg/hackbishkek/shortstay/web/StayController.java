package kg.hackbishkek.shortstay.web;

import kg.hackbishkek.shortstay.model.BlockRequest;
import kg.hackbishkek.shortstay.model.Booking;
import kg.hackbishkek.shortstay.model.BookingRequest;
import kg.hackbishkek.shortstay.model.BookingView;
import kg.hackbishkek.shortstay.model.CalendarDay;
import kg.hackbishkek.shortstay.model.Listing;
import kg.hackbishkek.shortstay.model.ListingCard;
import kg.hackbishkek.shortstay.model.PricesRequest;
import kg.hackbishkek.shortstay.model.Quote;
import kg.hackbishkek.shortstay.dto.AuthResponse;
import kg.hackbishkek.shortstay.model.NewListingRequest;
import kg.hackbishkek.shortstay.service.AuthService;
import kg.hackbishkek.shortstay.service.StayService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * REST API. Даты — YYYY-MM-DD. Выезд (checkOut / to) не включается: это утро после последней ночи.
 * CrossOrigin("*") — чтобы фронт с другого домена мог ходить на API (для демо).
 *
 * Без входа: /health и /listings/** (смотреть объявления).
 * С входом (заголовок Authorization: Bearer <token>): брони, «мои брони», кабинет хозяина.
 * Один аккаунт на всё: хозяином становишься, когда добавляешь своё объявление.
 */
@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class StayController {

    private final StayService service;
    private final AuthService authService;

    public StayController(StayService service, AuthService authService) {
        this.service = service;
        this.authService = authService;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }

    // ---------------- Гость ----------------

    /**
     * Список с фильтрами. Все параметры необязательные.
     * Пример: /api/listings?checkIn=2026-12-20&checkOut=2026-12-23&guests=1&docs=true&maxKm=2&sort=price
     * При выбранных датах по умолчанию возвращаются только свободные (onlyAvailable=false — все).
     */
    @GetMapping("/listings")
    public List<ListingCard> listings(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
            @RequestParam(required = false) Integer guests,
            @RequestParam(required = false) Boolean docs,
            @RequestParam(required = false) Boolean workspace,
            @RequestParam(required = false) Double maxKm,
            @RequestParam(required = false) Integer maxPrice,
            @RequestParam(required = false) Boolean onlyAvailable,
            @RequestParam(required = false) String sort) {
        return service.search(checkIn, checkOut, guests, docs, workspace, maxKm, maxPrice, onlyAvailable, sort);
    }

    @GetMapping("/listings/{id}")
    public Listing listing(@PathVariable long id) {
        return service.listing(id);
    }

    /** Ночи с ценой и занятостью: /api/listings/1/calendar?from=2026-12-01&to=2027-02-01 */
    @GetMapping("/listings/{id}/calendar")
    public List<CalendarDay> calendar(@PathVariable long id,
                                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.calendar(id, from, to);
    }

    /** Итог за даты: /api/listings/1/quote?checkIn=2026-12-20&checkOut=2026-12-23 */
    @GetMapping("/listings/{id}/quote")
    public Quote quote(@PathVariable long id,
                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {
        return service.quote(id, checkIn, checkOut);
    }

    // ---------------- Гость (нужен вход) ----------------

    /**
     * Заявка на бронь от вошедшего гостя. guestName / guestPhone можно не слать — возьмём из аккаунта.
     * Ответ: бронь со статусом PENDING и expiresAt (до когда хозяин должен ответить).
     */
    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    public Booking createBooking(@AuthenticationPrincipal Long userId, @RequestBody BookingRequest request) {
        AuthResponse me = authService.me(userId);
        return service.createBooking(request, userId, me.name(), me.phone());
    }

    /** Мои заявки как гостя (новые сверху). */
    @GetMapping("/me/bookings")
    public List<BookingView> myBookings(@AuthenticationPrincipal Long userId) {
        return service.myBookings(userId);
    }

    /** Статус заявки: видит гость этой заявки или хозяин объявления. Адрес и телефон хозяина — только когда CONFIRMED. */
    @GetMapping("/bookings/{code}")
    public BookingView booking(@AuthenticationPrincipal Long userId, @PathVariable String code) {
        return service.view(code, userId);
    }

    /** Похожие свободные квартиры на те же даты (для DECLINED / EXPIRED). */
    @GetMapping("/bookings/{code}/similar")
    public List<ListingCard> similar(@AuthenticationPrincipal Long userId, @PathVariable String code,
                                     @RequestParam(defaultValue = "6") int limit) {
        return service.similar(code, userId, Math.min(Math.max(limit, 1), 12));
    }

    @PostMapping("/bookings/{code}/cancel")
    public Booking cancel(@AuthenticationPrincipal Long userId, @PathVariable String code) {
        return service.cancelByGuest(code, userId);
    }

    // ---------------- Хозяин (нужен вход, только свои объявления) ----------------

    /** Добавить объявление: кто добавил, тот и хозяин. */
    @PostMapping("/host/listings")
    @ResponseStatus(HttpStatus.CREATED)
    public Listing createListing(@AuthenticationPrincipal Long userId, @RequestBody NewListingRequest request) {
        AuthResponse me = authService.me(userId);
        return service.createListing(userId, me.name(), me.phone(), request);
    }

    /** Мои объявления. */
    @GetMapping("/host/listings")
    public List<Listing> myListings(@AuthenticationPrincipal Long userId) {
        return service.myListings(userId);
    }

    /** Все заявки на мои объявления (новые сверху). */
    @GetMapping("/host/bookings")
    public List<Booking> hostBookings(@AuthenticationPrincipal Long userId) {
        return service.hostBookings(userId);
    }

    @GetMapping("/host/listings/{id}/bookings")
    public List<Booking> hostListingBookings(@AuthenticationPrincipal Long userId, @PathVariable long id) {
        return service.bookingsFor(id, userId);
    }

    @PostMapping("/host/bookings/{code}/confirm")
    public Booking confirm(@AuthenticationPrincipal Long userId, @PathVariable String code) {
        return service.confirm(code, userId);
    }

    @PostMapping("/host/bookings/{code}/decline")
    public Booking decline(@AuthenticationPrincipal Long userId, @PathVariable String code) {
        return service.decline(code, userId);
    }

    /** Закрыть ночи [from, to) — бронь пришла не через Lalafo. */
    @PostMapping("/host/listings/{id}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void block(@AuthenticationPrincipal Long userId, @PathVariable long id, @RequestBody BlockRequest request) {
        service.block(id, userId, request.from(), request.to());
    }

    @DeleteMapping("/host/listings/{id}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblock(@AuthenticationPrincipal Long userId, @PathVariable long id,
                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        service.unblock(id, userId, from, to);
    }

    @PutMapping("/host/listings/{id}/prices")
    public Listing prices(@AuthenticationPrincipal Long userId, @PathVariable long id, @RequestBody PricesRequest request) {
        return service.updatePrices(id, userId, request.weekdayPrice(), request.weekendPrice());
    }
}
