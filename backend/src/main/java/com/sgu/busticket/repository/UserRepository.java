package com.sgu.busticket.repository;

import com.sgu.busticket.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);
    boolean existsByUsername(String username);
    Optional<User> findFirstByEmailIgnoreCase(String email);
    Optional<User> findByGoogleId(String googleId);
}