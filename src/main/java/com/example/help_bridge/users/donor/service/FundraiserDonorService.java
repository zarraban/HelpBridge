package com.example.help_bridge.users.donor.service;

import com.example.help_bridge.fundraising.fundraiser.exception.FundraiserNotFoundException;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository;
import com.example.help_bridge.fundraising.fundraiser.security.FundraiserAccessPolicy;
import com.example.help_bridge.users.donor.dto.request.DonorRequest;
import com.example.help_bridge.users.donor.dto.response.DonorResponse;
import com.example.help_bridge.users.donor.exception.DonorNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * The donor list of one fundraiser, kept by the volunteers who work on it. Every call checks that the caller
 * works on this fundraiser and that a donor belongs to it, so nobody reaches the donors of another fundraiser.
 */
@Service
@RequiredArgsConstructor
public class FundraiserDonorService {

    public record DonorDetails(String firstName, String lastName, String email, String phone) {}

    private final DonorService donors;
    private final FundraiserRepository fundraisers;
    private final FundraiserAccessPolicy access;

    public List<DonorResponse> list(Long fundraiserId) {
        requireWork(fundraiserId);
        return donors.getDonorsByFundraiserId(fundraiserId);
    }

    public DonorResponse get(Long fundraiserId, Long donorId) {
        requireWork(fundraiserId);
        return ownDonor(fundraiserId, donorId);
    }

    public DonorResponse add(Long fundraiserId, DonorDetails details) {
        requireWork(fundraiserId);
        return donors.addNewDonor(request(fundraiserId, details));
    }

    public DonorResponse update(Long fundraiserId, Long donorId, DonorDetails details) {
        requireWork(fundraiserId);
        ownDonor(fundraiserId, donorId);
        return donors.updateDonorFields(donorId, request(fundraiserId, details));
    }

    public void delete(Long fundraiserId, Long donorId) {
        requireWork(fundraiserId);
        ownDonor(fundraiserId, donorId);
        donors.deleteDonorById(donorId);
    }

    private void requireWork(Long fundraiserId) {
        var fundraiser = fundraisers.findById(fundraiserId)
                .orElseThrow(() -> new FundraiserNotFoundException("Fundraiser with ID " + fundraiserId + " not found"));
        access.requireDonorWork(fundraiser);
    }

    private DonorResponse ownDonor(Long fundraiserId, Long donorId) {
        DonorResponse donor = donors.getDonorById(donorId);
        if (!fundraiserId.equals(donor.fundraiserId())) {
            throw new DonorNotFoundException("Donor with the specified ID was not found");
        }
        return donor;
    }

    private static DonorRequest request(Long fundraiserId, DonorDetails d) {
        return new DonorRequest(fundraiserId, d.firstName(), d.lastName(), d.email(), blankToNull(d.phone()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
