package kg.hackbishkek.shortstay.entity;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

/** Объявление в базе. Адрес и телефон хозяина — отдельно, гость видит их только после подтверждения. */
@Entity
@Table(name = "listings")
public class ListingEntity {

    @Id
    private Long id;

    @Column(nullable = false, length = 120) private String title;
    @Column(nullable = false, length = 60) private String district;
    private int rooms;
    private int maxGuests;
    private int weekdayPrice;
    private int weekendPrice;
    private boolean docsForAccounting;
    private boolean workspace;
    private double distanceKm;
    private int walkMinutes;
    @Column(length = 100) private String hostName;
    /** Ссылки на фото, по одной в строке. */
    @Column(length = 4000) private String photos;
    /** Удобства, по одному в строке. */
    @Column(length = 2000) private String amenities;
    private Long ownerId;
    @Column(length = 200) private String address;
    @Column(length = 30) private String hostPhone;

    /** Ночи, которые хозяин закрыл сам (бронь пришла не через Lalafo). */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "listing_blocked_nights", joinColumns = @JoinColumn(name = "listing_id"))
    @Column(name = "night")
    private Set<LocalDate> blockedNights = new HashSet<>();

    public ListingEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDistrict() { return district; }
    public void setDistrict(String district) { this.district = district; }
    public int getRooms() { return rooms; }
    public void setRooms(int rooms) { this.rooms = rooms; }
    public int getMaxGuests() { return maxGuests; }
    public void setMaxGuests(int maxGuests) { this.maxGuests = maxGuests; }
    public int getWeekdayPrice() { return weekdayPrice; }
    public void setWeekdayPrice(int weekdayPrice) { this.weekdayPrice = weekdayPrice; }
    public int getWeekendPrice() { return weekendPrice; }
    public void setWeekendPrice(int weekendPrice) { this.weekendPrice = weekendPrice; }
    public boolean isDocsForAccounting() { return docsForAccounting; }
    public void setDocsForAccounting(boolean docsForAccounting) { this.docsForAccounting = docsForAccounting; }
    public boolean isWorkspace() { return workspace; }
    public void setWorkspace(boolean workspace) { this.workspace = workspace; }
    public double getDistanceKm() { return distanceKm; }
    public void setDistanceKm(double distanceKm) { this.distanceKm = distanceKm; }
    public int getWalkMinutes() { return walkMinutes; }
    public void setWalkMinutes(int walkMinutes) { this.walkMinutes = walkMinutes; }
    public String getHostName() { return hostName; }
    public void setHostName(String hostName) { this.hostName = hostName; }
    public String getPhotos() { return photos; }
    public void setPhotos(String photos) { this.photos = photos; }
    public String getAmenities() { return amenities; }
    public void setAmenities(String amenities) { this.amenities = amenities; }
    public Long getOwnerId() { return ownerId; }
    public void setOwnerId(Long ownerId) { this.ownerId = ownerId; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getHostPhone() { return hostPhone; }
    public void setHostPhone(String hostPhone) { this.hostPhone = hostPhone; }
    public Set<LocalDate> getBlockedNights() { return blockedNights; }
    public void setBlockedNights(Set<LocalDate> blockedNights) { this.blockedNights = blockedNights; }
}
