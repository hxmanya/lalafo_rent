package kg.hackbishkek.shortstay.entity;

import jakarta.persistence.*;
import kg.hackbishkek.shortstay.model.BookingStatus;

import java.time.Instant;
import java.time.LocalDate;

/** Заявка на бронь в базе. id — случайный код из 6 символов. */
@Entity
@Table(name = "bookings")
public class BookingEntity {

    @Id
    @Column(length = 6)
    private String id;

    private long listingId;
    private LocalDate checkIn;
    private LocalDate checkOut;
    private int nights;
    private int guests;
    @Column(length = 60) private String guestName;
    @Column(length = 20) private String guestPhone;
    @Column(length = 300) private String comment;
    private boolean needDocs;
    private int totalPrice;
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private BookingStatus status;
    private Instant createdAt;
    private Instant expiresAt;
    private Long guestUserId;

    public BookingEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public long getListingId() { return listingId; }
    public void setListingId(long listingId) { this.listingId = listingId; }
    public LocalDate getCheckIn() { return checkIn; }
    public void setCheckIn(LocalDate checkIn) { this.checkIn = checkIn; }
    public LocalDate getCheckOut() { return checkOut; }
    public void setCheckOut(LocalDate checkOut) { this.checkOut = checkOut; }
    public int getNights() { return nights; }
    public void setNights(int nights) { this.nights = nights; }
    public int getGuests() { return guests; }
    public void setGuests(int guests) { this.guests = guests; }
    public String getGuestName() { return guestName; }
    public void setGuestName(String guestName) { this.guestName = guestName; }
    public String getGuestPhone() { return guestPhone; }
    public void setGuestPhone(String guestPhone) { this.guestPhone = guestPhone; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public boolean isNeedDocs() { return needDocs; }
    public void setNeedDocs(boolean needDocs) { this.needDocs = needDocs; }
    public int getTotalPrice() { return totalPrice; }
    public void setTotalPrice(int totalPrice) { this.totalPrice = totalPrice; }
    public BookingStatus getStatus() { return status; }
    public void setStatus(BookingStatus status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public Long getGuestUserId() { return guestUserId; }
    public void setGuestUserId(Long guestUserId) { this.guestUserId = guestUserId; }
}
