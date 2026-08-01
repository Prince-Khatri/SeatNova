package com.seatnova.movieservice.controller;

import com.seatnova.movieservice.entity.MovieStatus;
import com.seatnova.movieservice.exception.MovieNotFoundException;
import com.seatnova.movieservice.exception.MovieServiceExceptionHandler;
import com.seatnova.movieservice.service.MovieService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

@ExtendWith(MockitoExtension.class)
class MovieControllerTest {

    @Mock
    private MovieService movieService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = standaloneSetup(new MovieController(movieService))
                .setControllerAdvice(new MovieServiceExceptionHandler())
                .build();
    }

    @Test
    void collectionEndpointPassesAllFiltersTogether() throws Exception {
        when(movieService.getMovies("stellar", MovieStatus.RUNNING, "English", "Sci-Fi"))
                .thenReturn(List.of());

        mockMvc.perform(get("/movies")
                        .param("title", "stellar")
                        .param("status", "RUNNING")
                        .param("language", "English")
                        .param("genre", "Sci-Fi"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        verify(movieService).getMovies("stellar", MovieStatus.RUNNING, "English", "Sci-Fi");
    }

    @Test
    void missingMovieReturnsStableJsonError() throws Exception {
        UUID id = UUID.randomUUID();
        when(movieService.getMovie(id)).thenThrow(new MovieNotFoundException(id));

        mockMvc.perform(get("/movies/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Movie not found with id: " + id))
                .andExpect(jsonPath("$.path").value("/movies/" + id));
    }

    @Test
    void invalidStatusReturnsStableJsonError() throws Exception {
        mockMvc.perform(get("/movies").param("status", "INVALID"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'status'"))
                .andExpect(jsonPath("$.path").value("/movies"));
    }

    @Test
    void malformedJsonReturnsStableJsonError() throws Exception {
        mockMvc.perform(post("/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Malformed JSON request"))
                .andExpect(jsonPath("$.path").value("/movies"));
    }

    @Test
    void invalidRequestReturnsStableJsonError() throws Exception {
        mockMvc.perform(post("/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "",
                                  "description": "Description",
                                  "duration": 120,
                                  "releaseDate": "2026-08-01",
                                  "certificate": "U/A",
                                  "genres": [],
                                  "languages": []
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("title: Title is required."))
                .andExpect(jsonPath("$.path").value("/movies"));
    }
}
