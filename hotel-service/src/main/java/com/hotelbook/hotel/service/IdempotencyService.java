package com.hotelbook.hotel.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hotelbook.hotel.entity.RequestIdempotency;
import com.hotelbook.hotel.repository.RequestIdempotencyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class IdempotencyService {
    
    private final RequestIdempotencyRepository requestIdempotencyRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public void storeResponse(String requestId, Object response) {
        try {
            String responseBody = objectMapper.writeValueAsString(response);
            RequestIdempotency idempotency = RequestIdempotency.builder() 
                .requestId(requestId)
                .endpoint("INTERNAL")
                .resultStatus(200)
                .responseBody(responseBody)
                .build();
            requestIdempotencyRepository.save(idempotency);
            log.debug("Stored response for requestId: {}", requestId);
        } catch (Exception e) {
            log.error("Error storing idempotency response", e);
        }
    }

    public boolean isAlreadyProcessed(String requestId) {
        boolean exists = requestIdempotencyRepository.findByRequestId(requestId).isPresent();
        log.debug("Idempotency check for requestId: {} - exists: {}", requestId, exists);
        return exists;
    }

    public <T> T getStoredResponse(String requestId, Class<T> responseClass) {
        try {
            RequestIdempotency idempotency = requestIdempotencyRepository.findByRequestId(requestId)
                .orElse(null);
            if (idempotency != null && idempotency.getResponseBody() != null) {
                return objectMapper.readValue(idempotency.getResponseBody(), responseClass);
            }
        }  catch (Exception e) {
            log.error("Error retrieving idempotency response", e);
        }
        return null;
    }
}
