package com.seatnova.theatreservice.repository;

import com.seatnova.theatreservice.entity.Show;
import com.seatnova.theatreservice.entity.ShowStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShowRepository extends JpaRepository<Show, UUID> {
    List<Show> findByScreen_Theatre_City(String city);

    List<Show> findByMovieId(UUID movieId);

    List<Show> findByScreenId(UUID id);

    List<Show> findByScreenIdAndStatus(UUID id, ShowStatus status);

    boolean existsByIdAndStatus(UUID id, ShowStatus status);

    Optional<Show> findByIdAndStatus(UUID id, ShowStatus status);
}
