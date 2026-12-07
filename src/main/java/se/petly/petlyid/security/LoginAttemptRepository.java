package se.petly.petlyid.security;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

public interface LoginAttemptRepository extends JpaRepository<LoginAttempt, Long> {

    long countByEmailAndAttemptedAtAfter(String email, Instant since);

    @Transactional
    @Modifying
    @Query("delete from LoginAttempt a where a.email = :email")
    void deleteByEmail(@Param("email") String email);

    @Transactional
    @Modifying
    @Query("delete from LoginAttempt a where a.attemptedAt < :before")
    void deleteOlderThan(@Param("before") Instant before);
}
