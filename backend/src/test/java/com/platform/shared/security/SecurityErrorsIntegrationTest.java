package com.platform.shared.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Semântica 401 × 403 da camada de segurança: o front web só renova a sessão no 401, então token
 * ausente/expirado PRECISA ser 401 (antes era 403 → aba voltando do sleep era deslogada).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityErrorsIntegrationTest {

    @Autowired MockMvc mvc;

    @Test
    void protectedEndpoint_withoutToken_is401Json() throws Exception {
        mvc.perform(get("/api/dashboard/me"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void protectedEndpoint_withExpiredOrGarbageToken_is401() throws Exception {
        mvc.perform(get("/api/dashboard/me").header("Authorization", "Bearer nao.e.jwt"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "aluno@x.com", roles = "STUDENT")
    void adminEndpoint_asStudent_is403Json() throws Exception {
        mvc.perform(get("/api/admin/users"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @WithMockUser(username = "aluno@x.com", roles = "STUDENT")
    void unknownRoute_whenAuthenticated_is404NotServerError() throws Exception {
        mvc.perform(get("/api/rota-que-nao-existe"))
            .andExpect(status().isNotFound());
    }
}
