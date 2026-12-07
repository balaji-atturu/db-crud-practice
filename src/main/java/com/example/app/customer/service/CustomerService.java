package com.example.app.customer.service;

import com.example.app.common.ConflictException;
import com.example.app.common.NotFoundException;
import com.example.app.customer.api.CustomerDtos.CreateCustomerRequest;
import com.example.app.customer.api.CustomerDtos.CustomerResponse;
import com.example.app.customer.api.CustomerDtos.UpdateCustomerRequest;
import com.example.app.customer.domain.Customer;
import com.example.app.customer.domain.CustomerRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * Business logic + transaction boundaries live here (not in the controller, not in the repository).
 * Class-level readOnly=true is the common company default; write methods override it.
 */
@Service
@Transactional(readOnly = true)
public class CustomerService {

    private final CustomerRepository repository;
    private final Clock clock;

    public CustomerService(CustomerRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    // ---------- CREATE ----------
    @Transactional
    public CustomerResponse create(CreateCustomerRequest req) {
        String email = normalizeEmail(req.email());
        if (repository.existsByEmailIgnoreCaseAndDeletedAtIsNull(email)) {
            throw new ConflictException("A customer with email " + email + " already exists");
        }
        Customer saved = repository.save(new Customer(req.firstName().trim(), req.lastName().trim(), email, req.phone()));
        return CustomerResponse.from(saved);   // INSERT runs here (IDENTITY ids are generated immediately)
    }

    // ---------- READ ----------
    public CustomerResponse get(Long id) {
        return CustomerResponse.from(findActive(id));
    }

    public Page<CustomerResponse> list(String query, Pageable pageable) {
        Page<Customer> page = (query == null || query.isBlank())
                ? repository.findAllByDeletedAtIsNull(pageable)
                : repository.search(query.trim(), pageable);
        return page.map(CustomerResponse::from);
    }

    // ---------- UPDATE ----------
    @Transactional
    public CustomerResponse update(Long id, UpdateCustomerRequest req) {
        Customer customer = findActive(id);
        if (!customer.getVersion().equals(req.version())) {
            throw new ConflictException("Customer " + id + " was modified by someone else (your version "
                    + req.version() + ", current version " + customer.getVersion() + "). Reload and retry.");
        }
        String email = normalizeEmail(req.email());
        if (!email.equalsIgnoreCase(customer.getEmail()) && repository.existsByEmailIgnoreCaseAndDeletedAtIsNull(email)) {
            throw new ConflictException("A customer with email " + email + " already exists");
        }
        customer.update(req.firstName().trim(), req.lastName().trim(), email, req.phone(), req.status());
        // No save() call needed: dirty checking issues
        //   UPDATE customer SET ..., version = version + 1 WHERE id = ? AND version = ?
        // at commit. If another transaction committed first, that UPDATE matches 0 rows -> optimistic lock failure (409).
        repository.flush();                    // run the UPDATE now so the response shows the new version
        return CustomerResponse.from(customer);
    }

    // ---------- DELETE (soft) ----------
    @Transactional
    public void delete(Long id) {
        Customer customer = findActive(id);
        customer.softDelete(Instant.now(clock));   // UPDATE customer SET deleted_at = ? ... (row is kept)
    }

    private Customer findActive(Long id) {
        return repository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new NotFoundException("Customer " + id + " not found"));
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }
}
