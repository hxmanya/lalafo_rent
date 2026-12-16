package kg.hackbishkek.shortstay.repository;

import kg.hackbishkek.shortstay.entity.BookingEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepository extends JpaRepository<BookingEntity, String> {
}
