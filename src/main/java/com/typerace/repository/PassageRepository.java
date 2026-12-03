package com.typerace.repository;

import com.typerace.domain.Passage;
import com.typerace.domain.PassageMode;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PassageRepository extends JpaRepository<Passage, UUID> {
    List<Passage> findByMode(PassageMode mode);
}
