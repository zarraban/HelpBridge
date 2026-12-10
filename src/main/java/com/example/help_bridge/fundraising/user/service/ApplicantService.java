package com.example.help_bridge.fundraising.user.service;

import com.example.help_bridge.fundraising.user.entity.User;
import com.example.help_bridge.fundraising.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ApplicantService {

    private final UserRepository users;

    public Optional<Long> findIdByEmail(String email) {
        return users.findByEmailIgnoreCase(email).map(User::getId);
    }

    public Optional<String> findPhone(Long userId) {
        return users.findById(userId).map(User::getPhone).filter(phone -> !phone.isBlank());
    }
}
