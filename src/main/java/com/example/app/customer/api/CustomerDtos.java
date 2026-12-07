package com.example.app.customer.api;

import com.example.app.customer.domain.Customer;
import com.example.app.customer.domain.CustomerStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * API contracts (DTOs). Kept separate from the entity so the DB design can change
 * without breaking API clients, and clients can never set id/version/audit fields directly.
 */
public final class CustomerDtos {

    private CustomerDtos() {
    }

    public record CreateCustomerRequest(
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName,
            @NotBlank @Email @Size(max = 255) String email,
            @Pattern(regexp = "^\\+?[0-9 ()-]{7,20}$", message = "must be a valid phone number") String phone) {
    }

    /** Full update (PUT). The client sends the version it last read; a mismatch means someone else changed it. */
    public record UpdateCustomerRequest(
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName,
            @NotBlank @Email @Size(max = 255) String email,
            @Pattern(regexp = "^\\+?[0-9 ()-]{7,20}$", message = "must be a valid phone number") String phone,
            @NotNull CustomerStatus status,
            @NotNull Long version) {
    }

    public record CustomerResponse(
            Long id,
            String firstName,
            String lastName,
            String email,
            String phone,
            CustomerStatus status,
            Long version,
            Instant createdAt,
            Instant updatedAt) {

        public static CustomerResponse from(Customer c) {
            return new CustomerResponse(c.getId(), c.getFirstName(), c.getLastName(), c.getEmail(), c.getPhone(),
                    c.getStatus(), c.getVersion(), c.getCreatedAt(), c.getUpdatedAt());
        }
    }
}
