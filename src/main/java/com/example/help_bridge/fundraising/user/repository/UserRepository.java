package com.example.help_bridge.fundraising.user.repository;

import com.example.help_bridge.fundraising.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    long countByBlockedTrue();

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);
}