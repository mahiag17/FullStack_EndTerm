package com.example.repository;

import com.example.model.AntiCheatFlag;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AntiCheatFlagRepository
        extends JpaRepository<AntiCheatFlag, Long> {

    List<AntiCheatFlag> findByRaceResult_Id(
        Long raceResultId
    );
}