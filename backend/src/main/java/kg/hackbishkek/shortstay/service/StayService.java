package kg.hackbishkek.shortstay.service;

import kg.hackbishkek.shortstay.model.Booking;
import kg.hackbishkek.shortstay.model.BookingRequest;
import kg.hackbishkek.shortstay.model.BookingStatus;
import kg.hackbishkek.shortstay.model.BookingView;
import kg.hackbishkek.shortstay.model.CalendarDay;
import kg.hackbishkek.shortstay.model.Listing;
import kg.hackbishkek.shortstay.model.ListingCard;
import kg.hackbishkek.shortstay.model.Quote;
import kg.hackbishkek.shortstay.persistence.StayStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Вся логика MVP. Объявления и брони хранятся в базе (StayStore): при старте загружаются в память,
 * каждое изменение сразу записывается в базу. Поэтому после перезапуска сервера ничего не теряется.
 *
 * Ночь занята, если хозяин закрыл её сам ИЛИ на неё есть активная заявка (PENDING / CONFIRMED).
 * Поэтому при отклонении, истечении или отмене даты освобождаются автоматически.
 *
 * Все публичные методы synchronized: нагрузка маленькая, зато двойной брони точно не будет.
 */
@Service
public class StayService {

    public static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");
    private static final int MAX_NIGHTS = 30;
    private static final int MAX_PENDING_PER_PHONE = 2;
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final BookingNotifier notifier;
    private final Duration ttl;
    private final SecureRandom random = new SecureRandom();

    private final Map<Long, Listing> listings = new LinkedHashMap<>();
    private final Map<Long, String> addresses = new HashMap<>();   // показываем только после подтверждения
    private final Map<Long, String> hostPhones = new HashMap<>();  // показываем только после подтверждения
    private final Map<Long, Set<LocalDate>> hostBlocked = new HashMap<>();
    private final Map<String, Booking> bookings = new LinkedHashMap<>();

    private final StayStore store;

    /** ttl-minutes = сколько ждём ответа хозяина. В демо ставим 2, в описании продукта — 60. */
    @Autowired
    public StayService(BookingNotifier notifier,
                       @Value("${app.booking.ttl-minutes:60}") long ttlMinutes,
                       StayStore store) {
        this.notifier = notifier;
        this.ttl = Duration.ofMinutes(ttlMinutes);
        this.store = store;
        List<StayStore.StoredListing> saved = store.loadListings();
        if (saved.isEmpty()) {
            seed();               // первая загрузка: 14 демо-квартир
            listings.keySet().forEach(this::persistListing);
        } else {
            for (StayStore.StoredListing sl : saved) {
                long id = sl.listing().id();
                listings.put(id, sl.listing());
                addresses.put(id, sl.address());
                hostPhones.put(id, sl.hostPhone());
                hostBlocked.put(id, new HashSet<>(sl.blockedNights()));
            }
        }
        for (Booking b : store.loadBookings()) {
            bookings.put(b.id(), b);
        }
    }

    /** Для юнит-тестов: без базы. */
    public StayService(BookingNotifier notifier, long ttlMinutes) {
        this(notifier, ttlMinutes, StayStore.NONE);
    }

    // =====================================================================
    // Гость: поиск, календарь, цена
    // =====================================================================

    public synchronized List<ListingCard> search(LocalDate checkIn, LocalDate checkOut, Integer guests,
                                                 Boolean docs, Boolean workspace, Double maxKm,
                                                 Integer maxPrice, Boolean onlyAvailable, String sort) {
        expireOverdue();
        boolean hasDates = checkIn != null && checkOut != null;
        if (hasDates) {
            validateStay(checkIn, checkOut);
        }
        List<ListingCard> result = new ArrayList<>();
        for (Listing l : listings.values()) {
            if (guests != null && guests > l.maxGuests()) continue;
            if (Boolean.TRUE.equals(docs) && !l.docsForAccounting()) continue;
            if (Boolean.TRUE.equals(workspace) && !l.workspace()) continue;
            if (maxKm != null && l.distanceKm() > maxKm) continue;
            if (maxPrice != null && l.weekdayPrice() > maxPrice) continue;
            if (!hasDates) {
                result.add(new ListingCard(l, null, null, null));
                continue;
            }
            Quote q = quoteFor(l, checkIn, checkOut);
            // по умолчанию при выбранных датах показываем только свободные
            if (!q.available() && !Boolean.FALSE.equals(onlyAvailable)) continue;
            result.add(new ListingCard(l, q.available(), q.nights(), q.total()));
        }
        Comparator<ListingCard> byPrice = Comparator.comparingInt(c ->
                c.total() != null ? c.total() : c.listing().weekdayPrice());
        if ("distance".equals(sort)) {
            result.sort(Comparator.comparingDouble(c -> c.listing().distanceKm()));
        } else if ("price".equals(sort)) {
            result.sort(byPrice);
        }
        return result;
    }

    public synchronized Listing listing(long id) {
        Listing l = listings.get(id);
        if (l == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Объявление не найдено: " + id);
        }
        return l;
    }

    /** Ночи [from, to) с ценой и занятостью — для календаря с ценой под датой. */
    public synchronized List<CalendarDay> calendar(long listingId, LocalDate from, LocalDate to) {
        expireOverdue();
        Listing l = listing(listingId);
        if (from == null || to == null || !to.isAfter(from) || from.plusDays(92).isBefore(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Период календаря: от 1 до 92 дней");
        }
        List<CalendarDay> days = new ArrayList<>();
        for (LocalDate d = from; d.isBefore(to); d = d.plusDays(1)) {
            days.add(new CalendarDay(d, priceFor(l, d), isWeekend(d), isBusy(listingId, d)));
        }
        return days;
    }

    public synchronized Quote quote(long listingId, LocalDate checkIn, LocalDate checkOut) {
        expireOverdue();
        validateStay(checkIn, checkOut);
        return quoteFor(listing(listingId), checkIn, checkOut);
    }

    // =====================================================================
    // Гость: заявка и её статус
    // =====================================================================

    /**
     * Заявка от вошедшего гостя. Имя и телефон берутся из заявки, а если их нет — из аккаунта
     * (accountName / accountPhone). Своё же объявление бронировать нельзя.
     */
    public synchronized Booking createBooking(BookingRequest r, long guestUserId,
                                              String accountName, String accountPhone) {
        expireOverdue();
        Listing l = listing(r.listingId());
        if (Long.valueOf(guestUserId).equals(l.ownerId())) {
            throw bad("Это ваше объявление — бронировать его не нужно");
        }
        validateStay(r.checkIn(), r.checkOut());

        int guests = r.guests() == null ? 1 : r.guests();
        if (guests < 1 || guests > l.maxGuests()) {
            throw bad("Гостей: от 1 до " + l.maxGuests());
        }
        String name = clean(r.guestName() == null || r.guestName().isBlank() ? accountName : r.guestName());
        if (name.length() < 2 || name.length() > 60) {
            throw bad("Укажите имя (2–60 символов)");
        }
        String phone = normalizePhone(r.guestPhone() == null || r.guestPhone().isBlank() ? accountPhone : r.guestPhone());
        String comment = clean(r.comment());
        if (comment.length() > 300) {
            throw bad("Комментарий до 300 символов");
        }
        long pendingByPhone = bookings.values().stream()
                .filter(b -> b.status() == BookingStatus.PENDING && b.guestPhone().equals(phone))
                .count();
        if (pendingByPhone >= MAX_PENDING_PER_PHONE) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "У вас уже " + MAX_PENDING_PER_PHONE + " заявки ждут ответа. Дождитесь ответа или отмените одну");
        }

        Quote q = quoteFor(l, r.checkIn(), r.checkOut());
        if (!q.available()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Эти даты уже заняты — выберите другие");
        }
        Instant now = Instant.now();
        Booking b = new Booking(newCode(), l.id(), r.checkIn(), r.checkOut(), q.nights(), guests,
                name, phone, comment, Boolean.TRUE.equals(r.needDocs()), q.total(),
                BookingStatus.PENDING, now, now.plus(ttl), guestUserId);
        save(b);
        notifier.newBooking(b, l);
        return b;
    }

    /** Статус заявки. Видит только гость этой заявки или хозяин объявления. */
    public synchronized BookingView view(String bookingId, long userId) {
        expireOverdue();
        Booking b = booking(bookingId);
        Listing l = listing(b.listingId());
        if (!isGuest(b, userId) && !isOwner(l, userId)) {
            throw forbidden("Это не ваша заявка");
        }
        return toView(b, l);
    }

    /** Мои заявки как гостя, новые сверху. */
    public synchronized List<BookingView> myBookings(long userId) {
        expireOverdue();
        return bookings.values().stream()
                .filter(b -> isGuest(b, userId))
                .sorted(Comparator.comparing(Booking::createdAt).reversed())
                .map(b -> toView(b, listings.get(b.listingId())))
                .toList();
    }

    private BookingView toView(Booking b, Listing l) {
        boolean confirmed = b.status() == BookingStatus.CONFIRMED;
        long secondsLeft = b.status() == BookingStatus.PENDING
                ? Math.max(0, Duration.between(Instant.now(), b.expiresAt()).getSeconds()) : 0;
        return new BookingView(b.id(), b.status(), secondsLeft, b,
                new ListingCard(l, null, b.nights(), b.totalPrice()),
                confirmed ? addresses.get(l.id()) : null,
                confirmed ? hostPhones.get(l.id()) : null);
    }

    /** Похожие свободные варианты на те же даты — когда хозяин отклонил или не ответил. */
    public synchronized List<ListingCard> similar(String bookingId, long userId, int limit) {
        expireOverdue();
        Booking b = guestBooking(bookingId, userId);
        Listing original = listing(b.listingId());
        return search(b.checkIn(), b.checkOut(), b.guests(), b.needDocs() ? true : null,
                null, null, null, true, null).stream()
                .filter(c -> c.listing().id() != original.id())
                .sorted(Comparator.comparingInt(c -> Math.abs(c.listing().weekdayPrice() - original.weekdayPrice())))
                .limit(limit)
                .toList();
    }

    public synchronized Booking cancelByGuest(String bookingId, long userId) {
        expireOverdue();
        Booking b = guestBooking(bookingId, userId);
        if (b.status() != BookingStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Отменить можно только заявку, которая ждёт ответа");
        }
        Booking updated = save(b.withStatus(BookingStatus.CANCELLED));
        notifier.cancelledByGuest(updated, listing(b.listingId()));
        return updated;
    }

    // =====================================================================
    // Хозяин
    // =====================================================================

    /** Новое объявление: кто добавил, тот и хозяин. */
    public synchronized Listing createListing(long ownerId, String ownerName, String ownerPhone,
                                              kg.hackbishkek.shortstay.model.NewListingRequest r) {
        String title = clean(r.title());
        if (title.length() < 5 || title.length() > 120) throw bad("Название: от 5 до 120 символов");
        String district = clean(r.district());
        if (district.isEmpty() || district.length() > 60) throw bad("Укажите район");
        int rooms = r.rooms() == null ? 1 : r.rooms();
        int maxGuests = r.maxGuests() == null ? 2 : r.maxGuests();
        if (rooms < 1 || rooms > 10) throw bad("Комнат: от 1 до 10");
        if (maxGuests < 1 || maxGuests > 20) throw bad("Гостей: от 1 до 20");
        int wd = r.weekdayPrice() == null ? 0 : r.weekdayPrice();
        int we = r.weekendPrice() == null ? wd : r.weekendPrice();
        checkPrices(wd, we);
        String address = clean(r.address());
        if (address.length() < 5 || address.length() > 200) throw bad("Укажите адрес (его увидит только гость после подтверждения)");
        String phone = normalizePhone(r.hostPhone() == null || r.hostPhone().isBlank() ? ownerPhone : r.hostPhone());
        boolean docs = Boolean.TRUE.equals(r.docsForAccounting());
        boolean workspace = Boolean.TRUE.equals(r.workspace());
        List<String> photos = r.photos() == null ? List.of() : r.photos().stream()
                .filter(u -> u != null && u.startsWith("https://")).limit(10).toList();
        List<String> amenities = new ArrayList<>();
        if (r.amenities() != null) r.amenities().stream().map(StayService::clean)
                .filter(a -> !a.isEmpty() && a.length() <= 40).limit(20).forEach(amenities::add);
        if (workspace && !amenities.contains("Рабочий стол и стул")) amenities.add("Рабочий стол и стул");
        if (docs && !amenities.contains("Чек и акт для бухгалтерии")) amenities.add("Чек и акт для бухгалтерии");
        double km = r.distanceKm() == null ? 0 : Math.max(0, r.distanceKm());
        int walk = r.walkMinutes() == null ? 0 : Math.max(0, r.walkMinutes());

        long id = listings.keySet().stream().mapToLong(Long::longValue).max().orElse(0) + 1;
        Listing l = new Listing(id, title, district, rooms, maxGuests, wd, we, docs, workspace, km, walk,
                clean(ownerName), photos, List.copyOf(amenities), ownerId);
        listings.put(id, l);
        addresses.put(id, address);
        hostPhones.put(id, phone);
        hostBlocked.put(id, new HashSet<>());
        persistListing(id);
        return l;
    }

    /** Мои объявления как хозяина. */
    public synchronized List<Listing> myListings(long ownerId) {
        return listings.values().stream().filter(l -> isOwner(l, ownerId)).toList();
    }

    /** Все заявки на мои объявления, новые сверху. */
    public synchronized List<Booking> hostBookings(long ownerId) {
        expireOverdue();
        return bookings.values().stream()
                .filter(b -> isOwner(listings.get(b.listingId()), ownerId))
                .sorted(Comparator.comparing(Booking::createdAt).reversed())
                .toList();
    }

    /** Демо: 14 готовых объявлений отдаём демо-хозяину (у кого ещё нет хозяина). */
    public synchronized void assignSeedOwner(long ownerId) {
        for (Listing l : List.copyOf(listings.values())) {
            if (l.ownerId() == null) {
                listings.put(l.id(), l.withOwner(ownerId));
                persistListing(l.id());
            }
        }
    }

    public synchronized List<Booking> bookingsFor(long listingId, long ownerId) {
        expireOverdue();
        ownListing(listingId, ownerId);
        return bookings.values().stream()
                .filter(b -> b.listingId() == listingId)
                .sorted(Comparator.comparing(Booking::createdAt).reversed())
                .toList();
    }

    public synchronized Booking confirm(String bookingId, long ownerId) {
        return decide(bookingId, ownerId, BookingStatus.CONFIRMED);
    }

    public synchronized Booking decline(String bookingId, long ownerId) {
        return decide(bookingId, ownerId, BookingStatus.DECLINED);
    }

    private Booking decide(String bookingId, long ownerId, BookingStatus newStatus) {
        expireOverdue();
        Booking b = booking(bookingId);
        ownListing(b.listingId(), ownerId);
        if (b.status() == BookingStatus.EXPIRED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Заявка уже истекла — даты освобождены");
        }
        if (b.status() != BookingStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Заявка уже обработана: " + b.status());
        }
        return save(b.withStatus(newStatus));
    }

    /** Хозяин закрывает ночи [from, to) — бронь пришла по телефону/WhatsApp. */
    public synchronized void block(long listingId, long ownerId, LocalDate from, LocalDate to) {
        ownListing(listingId, ownerId);
        validateRange(from, to);
        Set<LocalDate> set = hostBlocked.get(listingId);
        for (LocalDate d = from; d.isBefore(to); d = d.plusDays(1)) {
            set.add(d);
        }
        persistListing(listingId);
    }

    /** Хозяин открывает ночи [from, to). Ночи под активными заявками остаются занятыми. */
    public synchronized void unblock(long listingId, long ownerId, LocalDate from, LocalDate to) {
        ownListing(listingId, ownerId);
        validateRange(from, to);
        Set<LocalDate> set = hostBlocked.get(listingId);
        for (LocalDate d = from; d.isBefore(to); d = d.plusDays(1)) {
            set.remove(d);
        }
        persistListing(listingId);
    }

    public synchronized Listing updatePrices(long listingId, long ownerId, Integer weekday, Integer weekend) {
        Listing l = ownListing(listingId, ownerId);
        int wd = weekday == null ? l.weekdayPrice() : weekday;
        int we = weekend == null ? l.weekendPrice() : weekend;
        checkPrices(wd, we);
        Listing updated = new Listing(l.id(), l.title(), l.district(), l.rooms(), l.maxGuests(), wd, we,
                l.docsForAccounting(), l.workspace(), l.distanceKm(), l.walkMinutes(), l.hostName(),
                l.photos(), l.amenities(), l.ownerId());
        listings.put(l.id(), updated);
        persistListing(l.id());
        return updated;
    }

    // =====================================================================
    // Таймер
    // =====================================================================

    /** Каждые 10 секунд: заявки без ответа хозяина истекают, даты освобождаются. */
    @Scheduled(fixedDelay = 10_000)
    public synchronized void expireOverdue() {
        Instant now = Instant.now();
        for (Booking b : List.copyOf(bookings.values())) {
            if (b.status() == BookingStatus.PENDING && now.isAfter(b.expiresAt())) {
                Booking expired = save(b.withStatus(BookingStatus.EXPIRED));
                notifier.expired(expired, listings.get(b.listingId()));
            }
        }
    }

    // =====================================================================
    // Внутреннее
    // =====================================================================

    private Quote quoteFor(Listing l, LocalDate checkIn, LocalDate checkOut) {
        List<Quote.NightPrice> breakdown = new ArrayList<>();
        int total = 0;
        boolean available = true;
        for (LocalDate d = checkIn; d.isBefore(checkOut); d = d.plusDays(1)) {
            int p = priceFor(l, d);
            breakdown.add(new Quote.NightPrice(d, p, isWeekend(d)));
            total += p;
            if (isBusy(l.id(), d)) {
                available = false;
            }
        }
        return new Quote(l.id(), checkIn, checkOut, breakdown.size(), breakdown, total, available);
    }

    private boolean isBusy(long listingId, LocalDate night) {
        if (hostBlocked.get(listingId).contains(night)) {
            return true;
        }
        for (Booking b : bookings.values()) {
            boolean active = b.status() == BookingStatus.PENDING || b.status() == BookingStatus.CONFIRMED;
            if (active && b.listingId() == listingId
                    && !night.isBefore(b.checkIn()) && night.isBefore(b.checkOut())) {
                return true;
            }
        }
        return false;
    }

    /** Ночь с пятницы на субботу и с субботы на воскресенье — по цене выходных. */
    static boolean isWeekend(LocalDate night) {
        DayOfWeek d = night.getDayOfWeek();
        return d == DayOfWeek.FRIDAY || d == DayOfWeek.SATURDAY;
    }

    static int priceFor(Listing l, LocalDate night) {
        return isWeekend(night) ? l.weekendPrice() : l.weekdayPrice();
    }

    private Booking booking(String id) {
        Booking b = id == null ? null : bookings.get(id.trim().toUpperCase());
        if (b == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Заявка не найдена");
        }
        return b;
    }

    private static boolean isOwner(Listing l, long userId) {
        return l != null && Long.valueOf(userId).equals(l.ownerId());
    }

    private static boolean isGuest(Booking b, long userId) {
        return Long.valueOf(userId).equals(b.guestUserId());
    }

    /** Объявление, если оно моё; иначе 403. */
    private Listing ownListing(long listingId, long ownerId) {
        Listing l = listing(listingId);
        if (!isOwner(l, ownerId)) {
            throw forbidden("Это не ваше объявление");
        }
        return l;
    }

    /** Заявка, если её отправил я; иначе 403. */
    private Booking guestBooking(String bookingId, long userId) {
        Booking b = booking(bookingId);
        if (!isGuest(b, userId)) {
            throw forbidden("Это не ваша заявка");
        }
        return b;
    }

    private static void checkPrices(int wd, int we) {
        if (wd < 300 || wd > 100_000 || we < 300 || we > 100_000) {
            throw bad("Цена должна быть от 300 до 100 000 сом");
        }
    }

    private static ResponseStatusException forbidden(String message) {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, message);
    }

    private Booking save(Booking b) {
        bookings.put(b.id(), b);
        store.saveBooking(b);
        return b;
    }

    private void persistListing(long id) {
        store.saveListing(listings.get(id), addresses.get(id), hostPhones.get(id), hostBlocked.get(id));
    }

    private String newCode() {
        String code;
        do {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 6; i++) {
                sb.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
            }
            code = sb.toString();
        } while (bookings.containsKey(code));
        return code;
    }

    private static void validateStay(LocalDate checkIn, LocalDate checkOut) {
        validateRange(checkIn, checkOut);
        if (checkIn.isBefore(LocalDate.now(BISHKEK))) {
            throw bad("Дата заезда уже прошла");
        }
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || !to.isAfter(from)) {
            throw bad("Дата выезда должна быть позже даты заезда");
        }
        if (from.plusDays(MAX_NIGHTS).isBefore(to)) {
            throw bad("Максимум " + MAX_NIGHTS + " ночей");
        }
    }

    /** Принимает 0700123456, 700123456, +996 700 123 456 → +996700123456. */
    public static String normalizePhone(String raw) {
        String digits = raw == null ? "" : raw.replaceAll("\\D", "");
        if (digits.startsWith("996")) digits = digits.substring(3);
        if (digits.startsWith("0")) digits = digits.substring(1);
        if (!digits.matches("[2579]\\d{8}")) {
            throw bad("Телефон в формате +996 XXX XXX XXX");
        }
        return "+996" + digits;
    }

    private static String clean(String s) {
        return s == null ? "" : s.replaceAll("[\\p{Cntrl}<>]", "").trim();
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    // =====================================================================
    // Демо-данные: 14 квартир в Бишкеке
    // =====================================================================

    private void seed() {
        add(1, "1 комната, Джал мкр, рядом с БЦ «Ала-Тоо», Wi‑Fi, рабочий стол", "Джал", 1, 2, 2500, 3000,
                true, true, 1.2, 15, "Азамат", "мкр Джал-29, д. 12, кв. 45, код 45К", "+996 700 111 201");
        add(2, "2 комнаты, Золотой квадрат, бульвар Эркиндик", "Центр", 2, 4, 3000, 3500,
                true, true, 0.8, 10, "Айгуль", "бул. Эркиндик 35, кв. 12", "+996 700 111 202");
        add(3, "Студия, 7 мкр, стиральная машина, парковка", "7 мкр", 1, 2, 2200, 2500,
                false, false, 3.4, 40, "Нурлан", "7 мкр, д. 18, кв. 30", "+996 700 111 203");
        add(4, "1 комната, Рабочий городок, ул. Садырбаева", "Рабочий городок", 1, 2, 2800, 3000,
                true, true, 2.1, 25, "Бакыт", "ул. Садырбаева 147, кв. 8", "+996 700 111 204");
        add(5, "1 комната, Джал мкр, тихий двор", "Джал", 1, 3, 2700, 3000,
                true, false, 1.5, 18, "Жылдыз", "мкр Джал-23, д. 7, кв. 19", "+996 700 111 205");
        add(6, "Студия, 12 мкр, Wi‑Fi", "12 мкр", 1, 2, 2400, 2800,
                false, true, 4.0, 45, "Эрлан", "12 мкр, д. 4, кв. 51", "+996 700 111 206");
        add(7, "1 комната, Ала-Арча, новый дом", "Ала-Арча", 1, 2, 2900, 3200,
                true, true, 2.6, 30, "Мээрим", "ул. Ахунбаева 98, кв. 77", "+996 700 111 207");
        add(8, "2 комнаты, Центр, у Филармонии", "Центр", 2, 4, 3100, 3400,
                true, true, 1.0, 12, "Тимур", "пр. Чуй 251, кв. 14", "+996 700 111 208");
        add(9, "Студия, Асанбай, рядом АУЦА", "Асанбай", 1, 2, 2300, 2600,
                false, true, 3.0, 35, "Динара", "мкр Асанбай, д. 21, кв. 3", "+996 700 111 209");
        add(10, "1 комната, Восток-5, балкон", "Восток-5", 1, 2, 2600, 2900,
                true, false, 4.5, 50, "Улан", "мкр Восток-5, д. 9, кв. 60", "+996 700 111 210");
        add(11, "1 комната, Филармония, кондиционер", "Центр", 1, 2, 3000, 3500,
                true, true, 0.9, 11, "Аида", "ул. Логвиненко 19, кв. 5", "+996 700 111 211");
        add(12, "2 комнаты, Бишкек Парк, для семьи", "Центр", 2, 5, 3800, 4500,
                false, false, 1.8, 22, "Руслан", "ул. Киевская 148, кв. 90", "+996 700 111 212");
        add(13, "1 комната, Политех, недорого", "Политех", 1, 2, 2000, 2300,
                false, false, 2.9, 33, "Гульмира", "ул. Сухомлинова 4, кв. 21", "+996 700 111 213");
        add(14, "2 комнаты, Асанбай, кухня-гостиная", "Асанбай", 2, 4, 3500, 4000,
                true, true, 3.2, 38, "Канат", "мкр Асанбай, д. 50, кв. 112", "+996 700 111 214");

        // Чтобы календари не были пустыми: хозяева уже закрыли часть ночей
        LocalDate t = LocalDate.now(BISHKEK);
        int[][] demo = {{1, 2, 4}, {1, 12, 14}, {2, 1, 3}, {3, 5, 8}, {4, 3, 5}, {5, 9, 11}, {6, 0, 2},
                {7, 6, 7}, {8, 2, 6}, {9, 10, 13}, {10, 4, 5}, {11, 1, 2}, {12, 7, 9}, {13, 3, 6}, {14, 11, 12}};
        for (int[] d : demo) {
            hostBlocked.get((long) d[0]).addAll(range(t.plusDays(d[1]), t.plusDays(d[2])));
        }
    }

    private void add(long id, String title, String district, int rooms, int maxGuests, int weekday, int weekend,
                     boolean docs, boolean workspace, double km, int walk, String host,
                     String address, String hostPhone) {
        List<String> photos = List.of(
                "https://picsum.photos/seed/flat" + id + "a/800/560",
                "https://picsum.photos/seed/flat" + id + "b/800/560",
                "https://picsum.photos/seed/flat" + id + "c/800/560");
        List<String> amenities = new ArrayList<>(List.of("Wi‑Fi", "Постельное бельё", "Стиральная машина"));
        if (workspace) amenities.add("Рабочий стол и стул");
        if (docs) amenities.add("Чек и акт для бухгалтерии");
        listings.put(id, new Listing(id, title, district, rooms, maxGuests, weekday, weekend, docs, workspace,
                km, walk, host, photos, List.copyOf(amenities), null));
        addresses.put(id, address);
        hostPhones.put(id, hostPhone);
        hostBlocked.put(id, new HashSet<>());
    }

    private static List<LocalDate> range(LocalDate from, LocalDate to) {
        List<LocalDate> list = new ArrayList<>();
        for (LocalDate d = from; d.isBefore(to); d = d.plusDays(1)) list.add(d);
        return list;
    }
}
