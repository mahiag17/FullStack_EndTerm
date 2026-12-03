package com.typerace.repository;

import com.typerace.domain.Racer;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RacerRepository extends JpaRepository<Racer, UUID> {
    Optional<Racer> findByUsername(String username);
}
