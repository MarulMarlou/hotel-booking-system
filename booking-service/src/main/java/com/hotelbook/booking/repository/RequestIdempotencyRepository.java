package com.hotelbook.booking.repository;

import com.hotelbook.booking.entity.RequestIdempotency;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RequestIdempotencyRepository extends JpaRepository<RequestIdempotency, Long> {

    Optional<RequestIdempotency> findByRequestId(String requestId);
}
