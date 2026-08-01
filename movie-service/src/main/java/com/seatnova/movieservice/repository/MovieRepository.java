package com.seatnova.movieservice.repository;

import com.seatnova.movieservice.entity.Movie;
import com.seatnova.movieservice.entity.MovieStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface MovieRepository extends JpaRepository<Movie, UUID> {
    Movie findFirstById(UUID id);

    @Query("""
            SELECT DISTINCT m
            FROM Movie m
            LEFT JOIN m.languages l
            LEFT JOIN m.genres g
            WHERE (:title = '' OR LOWER(m.title) LIKE LOWER(CONCAT('%', :title, '%')))
            AND (:status IS NULL OR m.status = :status)
            AND (:language = '' OR LOWER(l.name) = LOWER(:language))
            AND (:genre = '' OR LOWER(g.name) = LOWER(:genre))
    """)
    List<Movie> findAllByFilters(
            @Param("title") String title,
            @Param("status") MovieStatus status,
            @Param("language") String language,
            @Param("genre") String genre
    );
}
