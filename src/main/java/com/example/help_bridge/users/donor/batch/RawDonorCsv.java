package com.example.help_bridge.users.donor.batch;

public record RawDonorCsv(
        String firstName,
        String lastName,
        String email,
        String phone
) {
}
