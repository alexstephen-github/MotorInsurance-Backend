package com.allianz.claims.service;

import com.allianz.claims.api.dto.response.ActivityEventResponse;
import com.allianz.claims.api.dto.response.PageResponse;
import com.allianz.claims.domain.entity.ActivityEvent;
import com.allianz.claims.domain.entity.Claim;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.domain.enums.ActivityEventType;
import com.allianz.claims.repository.ActivityEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ActivityService {

    private final ActivityEventRepository activityEventRepository;

    @Transactional
    public void recordEvent(Claim claim, ActivityEventType eventType, User actor, String details) {
        ActivityEvent event = ActivityEvent.builder()
                .claim(claim)
                .eventType(eventType)
                .actorUser(actor)
                .details(details)
                .build();
        activityEventRepository.save(event);
        log.debug("Activity recorded: type={}, claimId={}", eventType, claim.getId());
    }

    @Transactional(readOnly = true)
    public PageResponse<ActivityEventResponse> getTimeline(UUID claimId, Pageable pageable) {
        Page<ActivityEvent> page = activityEventRepository
                .findByClaimIdOrderByTimestampDesc(claimId, pageable);

        return new PageResponse<>(
                page.getContent().stream().map(this::toResponse).toList(),
                new PageResponse.PageInfo(
                        page.getNumber(), page.getSize(),
                        page.getTotalElements(), page.getTotalPages())
        );
    }

    private ActivityEventResponse toResponse(ActivityEvent event) {
        return new ActivityEventResponse(
                event.getId(),
                event.getClaim().getId(),
                event.getEventType(),
                event.getActorUser() != null ? event.getActorUser().getId() : null,
                event.getActorUser() != null ? event.getActorUser().getDisplayName() : "System",
                event.getTimestamp(),
                event.getDetails()
        );
    }
}
