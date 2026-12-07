package com.platform.shared.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Erros do cliente não podem virar 500 (inflava a taxa de 5xx e gerava ruído no Sentry). */
class GlobalExceptionHandlerTest {

    @RestController
    @RequestMapping("/t")
    static class DummyController {
        @GetMapping("/item/{id}")
        String item(@PathVariable UUID id) { return id.toString(); }

        @PostMapping(value = "/json", consumes = MediaType.APPLICATION_JSON_VALUE)
        String json(@RequestBody Map<String, Object> body) { return "ok"; }

        @GetMapping("/param")
        String param(@RequestParam int n) { return "ok"; }

        @GetMapping("/conflict")
        String conflict() { throw new DataIntegrityViolationException("duplicate key"); }

        @GetMapping("/race")
        String race() { throw new org.springframework.orm.ObjectOptimisticLockingFailureException("UserProgress", "id"); }

        @GetMapping("/boom")
        String boom() { throw new IllegalStateException("bug real"); }
    }

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new DummyController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @Test
    void invalidUuidInPath_is400() throws Exception {
        mvc.perform(get("/t/item/nao-uuid")).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void malformedJson_is400() throws Exception {
        mvc.perform(post("/t/json").contentType(MediaType.APPLICATION_JSON).content("{quebrado"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void wrongContentType_is415() throws Exception {
        mvc.perform(post("/t/json").contentType(MediaType.TEXT_PLAIN).content("x"))
            .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void missingRequestParam_is400() throws Exception {
        mvc.perform(get("/t/param")).andExpect(status().isBadRequest());
    }

    @Test
    void dataIntegrityViolation_is409() throws Exception {
        mvc.perform(get("/t/conflict")).andExpect(status().isConflict());
    }

    @Test
    void unknownRoute_is404() throws Exception {
        mvc.perform(get("/rota/que/nao/existe")).andExpect(status().isNotFound());
    }

    @Test
    void concurrentUpdate_is409() throws Exception {
        mvc.perform(get("/t/race")).andExpect(status().isConflict());
    }

    @Test
    void realBug_isStill500() throws Exception {
        mvc.perform(get("/t/boom")).andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.message").value("Erro interno do servidor"));
    }
}
