package com.allianz.claims.service;

import com.allianz.claims.api.dto.response.ActivityEventResponse;
import com.allianz.claims.api.dto.response.PageResponse;
import com.allianz.claims.domain.entity.ActivityEvent;
import com.allianz.claims.domain.entity.Claim;
import com.allianz.claims.domain.entity.Policy;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.domain.enums.ActivityEventType;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.domain.enums.PolicyStatus;
import com.allianz.claims.domain.enums.UserRole;
import com.allianz.claims.repository.ActivityEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ActivityServiceTest {

    @Mock private ActivityEventRepository activityEventRepository;
    @InjectMocks private ActivityService activityService;

    private Claim claim;
    private User actor;
    private final UUID claimId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        Policy policy = Policy.builder()
                .id(UUID.randomUUID()).policyNumber("ALZ-2026-00001")
                .vehicleRegistration("AB12 CDE").policyholderName("John")
                .coverageType("Comprehensive").coverageLimit(BigDecimal.valueOf(50000))
                .deductible(BigDecimal.valueOf(500)).status(PolicyStatus.ACTIVE).build();

        actor = User.builder().id(UUID.randomUUID()).email("user@test.com")
                .role(UserRole.POLICYHOLDER).displayName("John Smith").build();

        claim = Claim.builder().id(claimId).claimNumber("CLM-2026-00001")
                .policy(policy).policyholderUser(actor).submittedByUser(actor)
                .status(ClaimStatus.NEW_SUBMITTED)
                .incidentDate(LocalDate.now().minusDays(1))
                .incidentLocation("M6").incidentDescription("Collision")
                .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now()).build();
    }

    @Test
    void testRecordEvent_SavesCorrectEntity() {
        when(activityEventRepository.save(any(ActivityEvent.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        activityService.recordEvent(claim, ActivityEventType.CLAIM_SUBMITTED, actor, "Submitted");

        ArgumentCaptor<ActivityEvent> captor = ArgumentCaptor.forClass(ActivityEvent.class);
        verify(activityEventRepository).save(captor.capture());
        ActivityEvent saved = captor.getValue();
        assertThat(saved.getClaim()).isEqualTo(claim);
        assertThat(saved.getEventType()).isEqualTo(ActivityEventType.CLAIM_SUBMITTED);
        assertThat(saved.getActorUser()).isEqualTo(actor);
        assertThat(saved.getDetails()).isEqualTo("Submitted");
    }

    @Test
    void testGetTimeline_ReturnsMappedPagedResponse() {
        ActivityEvent event = ActivityEvent.builder()
                .id(UUID.randomUUID()).claim(claim)
                .eventType(ActivityEventType.CLAIM_SUBMITTED)
                .actorUser(actor).details("FNOL submitted")
                .timestamp(OffsetDateTime.now()).build();

        Page<ActivityEvent> page = new PageImpl<>(List.of(event), PageRequest.of(0, 20), 1);
        when(activityEventRepository.findByClaimIdOrderByTimestampDesc(eq(claimId), any()))
                .thenReturn(page);

        PageResponse<ActivityEventResponse> result = activityService.getTimeline(claimId, PageRequest.of(0, 20));

        assertThat(result.content()).hasSize(1);
        ActivityEventResponse resp = result.content().get(0);
        assertThat(resp.eventType()).isEqualTo(ActivityEventType.CLAIM_SUBMITTED);
        assertThat(resp.actorDisplayName()).isEqualTo("John Smith");
        assertThat(resp.actorUserId()).isEqualTo(actor.getId());
        assertThat(result.page().totalElements()).isEqualTo(1);
    }

    @Test
    void testGetTimeline_NullActor_UsesSystemLabel() {
        ActivityEvent event = ActivityEvent.builder()
                .id(UUID.randomUUID()).claim(claim)
                .eventType(ActivityEventType.CLAIM_SUBMITTED)
                .actorUser(null).details("System event")
                .timestamp(OffsetDateTime.now()).build();

        Page<ActivityEvent> page = new PageImpl<>(List.of(event), PageRequest.of(0, 20), 1);
        when(activityEventRepository.findByClaimIdOrderByTimestampDesc(eq(claimId), any()))
                .thenReturn(page);

        PageResponse<ActivityEventResponse> result = activityService.getTimeline(claimId, PageRequest.of(0, 20));

        assertThat(result.content().get(0).actorDisplayName()).isEqualTo("System");
        assertThat(result.content().get(0).actorUserId()).isNull();
    }
}
