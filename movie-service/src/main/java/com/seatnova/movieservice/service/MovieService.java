package com.seatnova.movieservice.service;

import com.seatnova.movieservice.dto.MovieRequest;
import com.seatnova.movieservice.dto.MovieResponse;
import com.seatnova.movieservice.entity.Movie;
import com.seatnova.movieservice.entity.MovieStatus;
import com.seatnova.movieservice.exception.MovieNotFoundException;
import com.seatnova.movieservice.repository.MovieRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MovieService {
    private final MovieRepository movieRepository;
    private final GenreService genreService;
    private final LanguageService languageService;

    public MovieResponse createMovie(@Valid MovieRequest movieRequest) {
        // preparing if the genres or languages doesn't exist.
        movieRequest.setGenres(this.genreService.saveGenre(movieRequest.getGenres()));
        movieRequest.setLanguages(this.languageService.saveLanguage(movieRequest.getLanguages()));

        Movie movie = new Movie(movieRequest);

        return new MovieResponse(movieRepository.save(movie));
    }

    public MovieResponse updateMovie(UUID id, @Valid MovieRequest movieRequest) {
        Movie movie = findMovie(id);

        // preparing if the genres or languages doesn't exist.
        movieRequest.setGenres(this.genreService.saveGenre(movieRequest.getGenres()));
        movieRequest.setLanguages(this.languageService.saveLanguage(movieRequest.getLanguages()));

        movie.setTitle(movieRequest.getTitle());
        movie.setDescription(movieRequest.getDescription());
        movie.setDuration(movieRequest.getDuration());
        movie.setReleaseDate(movieRequest.getReleaseDate());
        movie.setCertificate(movieRequest.getCertificate());
        movie.setPosterUrl(movieRequest.getPosterUrl());
        movie.setTrailerUrl(movieRequest.getTrailerUrl());
        movie.setGenres(movieRequest.getGenres());
        movie.setLanguages(movieRequest.getLanguages());

        return new MovieResponse(this.movieRepository.save(movie));
    }

    public void deleteMovie(UUID id) {
        this.movieRepository.delete(findMovie(id));
    }

    public MovieResponse updateStatus(UUID id, MovieStatus status) {
        Movie movie = findMovie(id);
        movie.setStatus(status);
        return new MovieResponse(movieRepository.save(movie));
    }

    public List<MovieResponse> getMovies(String title, MovieStatus status, String language, String genre) {
        return prepareResponse(
                this.movieRepository.findAllByFilters(normalize(title), status, normalize(language), normalize(genre))
        );
    }

    private List<MovieResponse> prepareResponse(List<Movie> movies) {
        return movies.stream().map(MovieResponse::new).toList();
    }

    public MovieResponse getMovie(UUID id) {
        return new MovieResponse(findMovie(id));
    }

    public List<MovieResponse> searchMovie(String title) {
        return getMovies(title, null, null, null);
    }

    private Movie findMovie(UUID id) {
        Movie movie = this.movieRepository.findFirstById(id);
        if (movie == null) {
            throw new MovieNotFoundException(id);
        }
        return movie;
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? "" : value.trim();
    }
}
