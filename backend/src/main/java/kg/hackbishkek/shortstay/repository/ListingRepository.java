package kg.hackbishkek.shortstay.repository;

import kg.hackbishkek.shortstay.entity.ListingEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ListingRepository extends JpaRepository<ListingEntity, Long> {
}
