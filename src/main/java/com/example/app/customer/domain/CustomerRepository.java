package com.example.app.customer.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * Spring Data JPA generates the SQL from the method names at startup.
 * Every query filters out soft-deleted rows (deletedAt IS NULL).
 */
public interface CustomerRepository extends JpaRepository<Customer, Long> {

    // SELECT ... FROM customer WHERE id = ? AND deleted_at IS NULL
    Optional<Customer> findByIdAndDeletedAtIsNull(Long id);

    // SELECT ... WHERE deleted_at IS NULL ORDER BY ... LIMIT ? OFFSET ?   (+ a COUNT query for total pages)
    Page<Customer> findAllByDeletedAtIsNull(Pageable pageable);

    boolean existsByEmailIgnoreCaseAndDeletedAtIsNull(String email);

    // Explicit JPQL when a derived name would get too long
    @Query("""
           select c from Customer c
           where c.deletedAt is null
             and (lower(c.firstName) like lower(concat('%', :q, '%'))
               or lower(c.lastName)  like lower(concat('%', :q, '%'))
               or lower(c.email)     like lower(concat('%', :q, '%')))
           """)
    Page<Customer> search(@Param("q") String query, Pageable pageable);
}
