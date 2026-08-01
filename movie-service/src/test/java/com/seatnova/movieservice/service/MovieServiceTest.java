package com.seatnova.movieservice.service;

import com.seatnova.movieservice.dto.MovieRequest;
import com.seatnova.movieservice.dto.MovieResponse;
import com.seatnova.movieservice.entity.Genre;
import com.seatnova.movieservice.entity.Language;
import com.seatnova.movieservice.entity.Movie;
import com.seatnova.movieservice.entity.MovieStatus;
import com.seatnova.movieservice.exception.MovieNotFoundException;
import com.seatnova.movieservice.repository.MovieRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MovieServiceTest {

    @Mock
    private MovieRepository movieRepository;
    @Mock
    private GenreService genreService;
    @Mock
    private LanguageService languageService;

    private MovieService movieService;

    @BeforeEach
    void setUp() {
        movieService = new MovieService(movieRepository, genreService, languageService);
    }

    @Test
    void updateMovieMutatesExistingEntityAndPreservesIdentityAndStatus() {
        UUID id = UUID.randomUUID();
        Movie existing = movie("Old title");
        existing.setId(id);
        existing.setStatus(MovieStatus.RUNNING);
        MovieRequest request = request("New title");
        Set<Genre> savedGenres = Set.of(genre("Drama"));
        Set<Language> savedLanguages = Set.of(language("Hindi"));

        when(movieRepository.findFirstById(id)).thenReturn(existing);
        when(genreService.saveGenre(request.getGenres())).thenReturn(savedGenres);
        when(languageService.saveLanguage(request.getLanguages())).thenReturn(savedLanguages);
        when(movieRepository.save(existing)).thenReturn(existing);

        MovieResponse response = movieService.updateMovie(id, request);

        ArgumentCaptor<Movie> savedMovie = ArgumentCaptor.forClass(Movie.class);
        verify(movieRepository).save(savedMovie.capture());
        assertSame(existing, savedMovie.getValue());
        assertEquals(id, response.getId());
        assertEquals("New title", response.getTitle());
        assertEquals(MovieStatus.RUNNING, response.getStatus());
        assertEquals(savedGenres, response.getGenres());
        assertEquals(savedLanguages, response.getLanguages());
    }

    @Test
    void updateMovieFailsBeforeCreatingRelationshipsWhenMovieIsMissing() {
        UUID id = UUID.randomUUID();
        MovieRequest request = request("Missing");
        when(movieRepository.findFirstById(id)).thenReturn(null);

        assertThrows(MovieNotFoundException.class, () -> movieService.updateMovie(id, request));

        verify(genreService, never()).saveGenre(request.getGenres());
        verify(languageService, never()).saveLanguage(request.getLanguages());
        verify(movieRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void getMovieThrowsForMissingMovie() {
        UUID id = UUID.randomUUID();
        when(movieRepository.findFirstById(id)).thenReturn(null);

        MovieNotFoundException exception =
                assertThrows(MovieNotFoundException.class, () -> movieService.getMovie(id));

        assertEquals("Movie not found with id: " + id, exception.getMessage());
    }

    @Test
    void getMoviesCombinesAndNormalizesAllFilters() {
        Movie matchingMovie = movie("Interstellar");
        when(movieRepository.findAllByFilters(
                "stellar", MovieStatus.RUNNING, "English", "Sci-Fi"
        )).thenReturn(List.of(matchingMovie));

        List<MovieResponse> responses = movieService.getMovies(
                " stellar ", MovieStatus.RUNNING, " English ", " Sci-Fi "
        );

        assertEquals(1, responses.size());
        assertEquals("Interstellar", responses.getFirst().getTitle());
        verify(movieRepository).findAllByFilters(
                "stellar", MovieStatus.RUNNING, "English", "Sci-Fi"
        );
    }

    private Movie movie(String title) {
        Movie movie = new Movie(request(title));
        movie.setId(UUID.randomUUID());
        return movie;
    }

    private MovieRequest request(String title) {
        return new MovieRequest(
                title,
                "Description",
                120,
                LocalDate.of(2026, 8, 1),
                "U/A",
                "poster",
                "trailer",
                Set.of(genre("Sci-Fi")),
                Set.of(language("English"))
        );
    }

    private Genre genre(String name) {
        Genre genre = new Genre();
        genre.setName(name);
        return genre;
    }

    private Language language(String name) {
        return Language.builder().name(name).build();
    }
}
