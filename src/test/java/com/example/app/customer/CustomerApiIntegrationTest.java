package com.example.app.customer;

import com.example.app.TestcontainersConfiguration;
import com.example.app.customer.domain.CustomerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration test: real HTTP layer (MockMvc) + real Spring context + a REAL MySQL 8.4 started by Testcontainers.
 * Flyway runs V1 against it, exactly as in production. (No H2: it behaves differently from MySQL.)
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CustomerApiIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired CustomerRepository repository;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAllInBatch();   // each test starts from an empty table
    }

    @Test
    void create_returns201_withLocationAndAuditFields() throws Exception {
        mvc.perform(post("/api/v1/customers").contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName":"Asha","lastName":"Rao","email":"Asha.Rao@Example.com","phone":"+91 98765 43210"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value("asha.rao@example.com"))   // normalized
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.createdAt").exists());
    }

    @Test
    void create_withInvalidBody_returns400_withFieldErrors() throws Exception {
        mvc.perform(post("/api/v1/customers").contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName":"","lastName":"Rao","email":"not-an-email"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.firstName").exists())
                .andExpect(jsonPath("$.errors.email").exists());
    }

    @Test
    void create_duplicateEmail_returns409() throws Exception {
        createCustomer("dup@example.com");
        mvc.perform(post("/api/v1/customers").contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName":"B","lastName":"B","email":"DUP@example.com"}
                        """))
                .andExpect(status().isConflict());
    }

    @Test
    void get_existing_returns200_andMissing_returns404() throws Exception {
        long id = createCustomer("ravi@example.com");
        mvc.perform(get("/api/v1/customers/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ravi@example.com"));
        mvc.perform(get("/api/v1/customers/{id}", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Not found"));
    }

    @Test
    void list_isPaginated_andSearchable() throws Exception {
        for (int i = 1; i <= 25; i++) {
            createCustomer("user" + i + "@example.com");
        }
        mvc.perform(get("/api/v1/customers").param("page", "0").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(10))
                .andExpect(jsonPath("$.totalElements").value(25))
                .andExpect(jsonPath("$.totalPages").value(3));
        mvc.perform(get("/api/v1/customers").param("q", "user7@"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void update_withCurrentVersion_succeeds_andStaleVersion_returns409() throws Exception {
        long id = createCustomer("meera@example.com");

        mvc.perform(put("/api/v1/customers/{id}", id).contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName":"Meera","lastName":"Iyer","email":"meera@example.com","status":"INACTIVE","version":0}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastName").value("Iyer"))
                .andExpect(jsonPath("$.status").value("INACTIVE"))
                .andExpect(jsonPath("$.version").value(1));

        // A second client still holding version 0 tries to overwrite -> rejected, no lost update
        mvc.perform(put("/api/v1/customers/{id}", id).contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName":"X","lastName":"Y","email":"meera@example.com","status":"ACTIVE","version":0}
                        """))
                .andExpect(status().isConflict());
    }

    @Test
    void delete_isSoft_rowStaysInDb_andEmailCanBeReused() throws Exception {
        long id = createCustomer("kiran@example.com");

        mvc.perform(delete("/api/v1/customers/{id}", id)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/customers/{id}", id)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/customers/{id}", id)).andExpect(status().isNotFound());

        // The row is still physically there, with deleted_at set (audit / recovery)
        Integer rows = jdbc.queryForObject("SELECT COUNT(*) FROM customer WHERE id = ? AND deleted_at IS NOT NULL", Integer.class, id);
        assertThat(rows).isEqualTo(1);

        // The unique index only covers active rows, so the email is free again
        createCustomer("kiran@example.com");
    }

    private long createCustomer(String email) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/customers").contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName":"Test","lastName":"User","email":"%s"}
                        """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();
        String location = result.getResponse().getHeader("Location");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }
}
