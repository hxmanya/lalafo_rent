package kg.hackbishkek.shortstay.model;

import java.util.List;

/**
 * Новое объявление от хозяина. Обязательно: title, district, weekdayPrice, address.
 * hostPhone не указан — берётся телефон из аккаунта. weekendPrice не указан — как в будни.
 */
public record NewListingRequest(
        String title,
        String district,
        Integer rooms,
        Integer maxGuests,
        Integer weekdayPrice,
        Integer weekendPrice,
        Boolean docsForAccounting,
        Boolean workspace,
        Double distanceKm,
        Integer walkMinutes,
        String address,
        String hostPhone,
        List<String> photos,
        List<String> amenities
) {
}
