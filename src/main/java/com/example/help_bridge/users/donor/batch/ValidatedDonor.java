package com.example.help_bridge.users.donor.batch;

import java.time.LocalDateTime;

public record ValidatedDonor(
        long fundraiserId,
        String firstName,
        String lastName,
        String email,
        String phone,
        LocalDateTime createdAt
) {
}
