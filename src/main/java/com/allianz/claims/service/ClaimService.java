package com.allianz.claims.service;

import com.allianz.claims.api.dto.request.CreateClaimRequest;
import com.allianz.claims.api.dto.response.*;
import com.allianz.claims.domain.entity.*;
import com.allianz.claims.domain.enums.ActivityEventType;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.domain.enums.UserRole;
import com.allianz.claims.exception.BusinessException;
import com.allianz.claims.exception.ResourceNotFoundException;
import com.allianz.claims.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ClaimService {

    private final ClaimRepository claimRepository;
    private final ClaimPartiesRepository claimPartiesRepository;
    private final PolicyRepository policyRepository;
    private final EvidenceRepository evidenceRepository;
    private final ActivityService activityService;
    private final UserRepository userRepository;
    private final SettlementRepository settlementRepository;

    @Transactional(readOnly = true)
    public PageResponse<ClaimSummaryResponse> listClaims(User currentUser, ClaimStatus statusFilter, Pageable pageable) {
        Page<Claim> page;

        if (currentUser.getRole() == UserRole.POLICYHOLDER) {
            if (statusFilter != null) {
                page = claimRepository.findByPolicyholderUserIdAndStatus(currentUser.getId(), statusFilter, pageable);
            } else {
                page = claimRepository.findByPolicyholderUserId(currentUser.getId(), pageable);
            }
        } else if (currentUser.getRole() == UserRole.CLAIMS_ADJUSTER) {
            if (statusFilter != null) {
                page = claimRepository.findByAssignedAdjusterIdAndStatus(currentUser.getId(), statusFilter, pageable);
            } else {
                page = claimRepository.findByAssignedAdjusterId(currentUser.getId(), pageable);
            }
        } else {
            if (statusFilter != null) {
                page = claimRepository.findByStatus(statusFilter, pageable);
            } else {
                page = claimRepository.findAll(pageable);
            }
        }

        return toPageResponse(page);
    }

    @Transactional
    public ClaimResponse submitClaim(User currentUser, CreateClaimRequest request) {
        if (request.incidentDate().isAfter(LocalDate.now())) {
            throw new BusinessException("Date of loss cannot be in the future");
        }

        Policy policy = policyRepository.findById(request.policyId())
                .orElseThrow(() -> new ResourceNotFoundException("Policy not found: " + request.policyId()));

        validatePoliceReport(request);

        User policyholderUser;
        if (request.policyholderUserId() != null) {
            if (currentUser.getRole() != UserRole.CLAIMS_HANDLER) {
                throw new BusinessException("Only a Claims Handler may submit a claim on behalf of a Policyholder");
            }
            policyholderUser = userRepository.findById(request.policyholderUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("Policyholder not found: " + request.policyholderUserId()));
            if (policyholderUser.getRole() != UserRole.POLICYHOLDER) {
                throw new BusinessException("Target user is not a Policyholder");
            }
        } else {
            policyholderUser = currentUser;
        }

        String claimNumber = generateClaimNumber();
        LocalTime incidentTime = LocalTime.parse(request.incidentTime(), DateTimeFormatter.ofPattern("HH:mm:ss"));

        Claim claim = Claim.builder()
                .claimNumber(claimNumber)
                .policy(policy)
                .policyholderUser(policyholderUser)
                .submittedByUser(currentUser)
                .status(ClaimStatus.NEW_SUBMITTED)
                .incidentDate(request.incidentDate())
                .incidentTime(incidentTime)
                .incidentLocation(request.incidentLocation())
                .incidentDescription(request.incidentDescription())
                .weatherConditions(request.weatherConditions())
                .roadConditions(request.roadConditions())
                .build();

        claim = claimRepository.save(claim);

        ClaimParties parties = ClaimParties.builder()
                .claim(claim)
                .injuriesReported(request.parties().injuriesReported())
                .policeReportFiled(request.parties().policeReportFiled())
                .policeReportNumber(request.parties().policeReportNumber())
                .otherDriverName(request.parties().otherDriverName())
                .otherVehicleReg(request.parties().otherVehicleReg())
                .otherInsurer(request.parties().otherInsurer())
                .build();

        claimPartiesRepository.save(parties);

        activityService.recordEvent(claim, ActivityEventType.CLAIM_SUBMITTED, currentUser,
                "FNOL claim submitted by " + currentUser.getRole().name().toLowerCase().replace('_', ' '));

        log.info("Claim submitted: claimNumber={}, userId={}", claimNumber, currentUser.getId());
        return toClaimResponse(claim);
    }

    @Transactional(readOnly = true)
    public ClaimDetailResponse getClaimDetail(User currentUser, UUID claimId) {
        Claim claim = findClaimWithAccessCheck(currentUser, claimId);
        ClaimParties parties = claimPartiesRepository.findByClaimId(claimId).orElse(null);
        int evidenceCount = evidenceRepository.findByClaimId(claimId).size();

        // US-07-003: load settlement amount for settled/closed claims
        BigDecimal settlementAmount = null;
        String outcomeMessage = null;
        if (claim.getStatus() == ClaimStatus.SETTLED || claim.getStatus() == ClaimStatus.CLOSED) {
            Settlement settlement = settlementRepository.findTopByClaimIdOrderBySubmittedAtDesc(claimId).orElse(null);
            if (settlement != null) {
                settlementAmount = settlement.getFinalPayout();
                String formatted = NumberFormat.getCurrencyInstance(Locale.UK).format(settlementAmount);
                outcomeMessage = "Your claim was settled and " + formatted + " was issued.";
            }
        }

        return toClaimDetailResponse(claim, parties, evidenceCount, settlementAmount, outcomeMessage);
    }

    private Claim findClaimWithAccessCheck(User currentUser, UUID claimId) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        if (currentUser.getRole() == UserRole.POLICYHOLDER
                && !claim.getPolicyholderUser().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("Access denied to claim: " + claimId);
        }

        return claim;
    }

    private void validatePoliceReport(CreateClaimRequest request) {
        if (Boolean.TRUE.equals(request.parties().policeReportFiled())
                && (request.parties().policeReportNumber() == null
                || request.parties().policeReportNumber().isBlank())) {
            throw new BusinessException("Police report number is required when police report is filed");
        }
    }

    private synchronized String generateClaimNumber() {
        int seq = claimRepository.findMaxClaimSequence() + 1;
        int year = OffsetDateTime.now().getYear();
        return String.format("CLM-%d-%05d", year, seq);
    }

    private PageResponse<ClaimSummaryResponse> toPageResponse(Page<Claim> page) {
        return new PageResponse<>(
                page.getContent().stream().map(this::toSummaryResponse).toList(),
                new PageResponse.PageInfo(page.getNumber(), page.getSize(),
                        page.getTotalElements(), page.getTotalPages())
        );
    }

    private ClaimSummaryResponse toSummaryResponse(Claim claim) {
        return new ClaimSummaryResponse(
                claim.getId(),
                claim.getClaimNumber(),
                claim.getPolicy().getPolicyNumber(),
                claim.getPolicy().getPolicyholderName(),
                claim.getPolicy().getVehicleRegistration(),
                claim.getStatus(),
                claim.getIncidentDate(),
                claim.getIncidentLocation(),
                claim.getCreatedAt()
        );
    }

    public ClaimResponse toClaimResponse(Claim claim) {
        return new ClaimResponse(
                claim.getId(),
                claim.getClaimNumber(),
                claim.getPolicy().getId(),
                claim.getPolicy().getPolicyNumber(),
                claim.getStatus(),
                claim.getIncidentDate(),
                claim.getIncidentLocation(),
                claim.getPolicyholderUser().getId(),
                claim.getAssignedAdjuster() != null ? claim.getAssignedAdjuster().getId() : null,
                claim.getCreatedAt(),
                claim.getUpdatedAt()
        );
    }

    private ClaimDetailResponse toClaimDetailResponse(Claim claim, ClaimParties parties,
                                                       int evidenceCount, BigDecimal settlementAmount,
                                                       String outcomeMessage) {
        ClaimPartiesResponse partiesResponse = parties != null ? new ClaimPartiesResponse(
                parties.getInjuriesReported(),
                parties.getPoliceReportFiled(),
                parties.getPoliceReportNumber(),
                parties.getOtherDriverName(),
                parties.getOtherVehicleReg(),
                parties.getOtherInsurer()
        ) : null;

        return new ClaimDetailResponse(
                claim.getId(),
                claim.getClaimNumber(),
                claim.getPolicy().getId(),
                claim.getPolicy().getPolicyNumber(),
                claim.getPolicy().getPolicyholderName(),
                claim.getPolicy().getVehicleRegistration(),
                claim.getPolicy().getCoverageType(),
                claim.getStatus(),
                claim.getIncidentDate(),
                claim.getIncidentTime(),
                claim.getIncidentLocation(),
                claim.getIncidentDescription(),
                claim.getWeatherConditions(),
                claim.getRoadConditions(),
                partiesResponse,
                evidenceCount,
                claim.getCreatedAt(),
                claim.getUpdatedAt(),
                settlementAmount,
                outcomeMessage
        );
    }
}
