package com.example.repository;

import com.example.model.Racer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository for Racer entity.
 */
@Repository
public interface RacerRepository extends JpaRepository<Racer, Long> {
    
    Optional<Racer> findByEmail(String email);
    
    Optional<Racer> findByUsername(String username);
    
    boolean existsByEmail(String email);
    
    boolean existsByUsername(String username);
}
