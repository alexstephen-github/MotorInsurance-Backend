package com.allianz.claims.service;

import com.allianz.claims.api.dto.response.EvidenceResponse;
import com.allianz.claims.domain.entity.Claim;
import com.allianz.claims.domain.entity.Evidence;
import com.allianz.claims.domain.entity.Policy;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.domain.enums.ClaimStatus;
import com.allianz.claims.domain.enums.PolicyStatus;
import com.allianz.claims.domain.enums.UserRole;
import com.allianz.claims.exception.BusinessException;
import com.allianz.claims.exception.ResourceNotFoundException;
import com.allianz.claims.repository.ClaimRepository;
import com.allianz.claims.repository.EvidenceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EvidenceServiceTest {

    @Mock private EvidenceRepository evidenceRepository;
    @Mock private ClaimRepository claimRepository;
    @Mock private ActivityService activityService;

    @InjectMocks private EvidenceService evidenceService;

    @TempDir Path tempDir;

    private Claim claim;
    private User uploader;
    private final UUID claimId = UUID.randomUUID();
    private final UUID evidenceId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(evidenceService, "uploadDir", tempDir.toString());

        Policy policy = Policy.builder()
                .id(UUID.randomUUID()).policyNumber("ALZ-2026-00123")
                .vehicleRegistration("AB12 CDE").policyholderName("John")
                .coverageType("Comprehensive").coverageLimit(BigDecimal.valueOf(50000))
                .deductible(BigDecimal.valueOf(500)).status(PolicyStatus.ACTIVE).build();

        uploader = User.builder().id(UUID.randomUUID()).email("user@test.com")
                .role(UserRole.POLICYHOLDER).displayName("John Smith").build();

        claim = Claim.builder().id(claimId).claimNumber("CLM-2026-00001")
                .policy(policy).policyholderUser(uploader).submittedByUser(uploader)
                .status(ClaimStatus.NEW_SUBMITTED)
                .incidentDate(LocalDate.now().minusDays(1))
                .incidentLocation("M6").incidentDescription("Collision")
                .createdAt(OffsetDateTime.now()).updatedAt(OffsetDateTime.now()).build();
    }

    @Test
    void testUploadEvidence_ValidJpeg_SavesAndReturnsResponse() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "photo.jpg", "image/jpeg", "image-bytes".getBytes());

        Evidence saved = Evidence.builder()
                .id(evidenceId).claim(claim).fileName("photo.jpg")
                .fileType("image/jpeg").fileSize(11L)
                .storagePath(tempDir.toString() + "/photo.jpg")
                .uploadedAt(OffsetDateTime.now()).build();

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(evidenceRepository.save(any(Evidence.class))).thenReturn(saved);
        doNothing().when(activityService).recordEvent(any(), any(), any(), any());

        EvidenceResponse response = evidenceService.uploadEvidence(claimId, file, uploader);

        assertThat(response).isNotNull();
        assertThat(response.fileName()).isEqualTo("photo.jpg");
        assertThat(response.fileType()).isEqualTo("image/jpeg");
        verify(activityService).recordEvent(any(), any(), eq(uploader), any());
    }

    @Test
    void testUploadEvidence_ValidPdf_IsAccepted() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "report.pdf", "application/pdf", "pdf-data".getBytes());

        Evidence saved = Evidence.builder().id(evidenceId).claim(claim)
                .fileName("report.pdf").fileType("application/pdf")
                .fileSize(8L).storagePath("/tmp/report.pdf")
                .uploadedAt(OffsetDateTime.now()).build();

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(evidenceRepository.save(any())).thenReturn(saved);
        doNothing().when(activityService).recordEvent(any(), any(), any(), any());

        EvidenceResponse response = evidenceService.uploadEvidence(claimId, file, uploader);
        assertThat(response.fileType()).isEqualTo("application/pdf");
    }

    @Test
    void testUploadEvidence_InvalidContentType_ThrowsBusiness() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "hack.exe", "application/octet-stream", new byte[]{0, 1});
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));

        assertThatThrownBy(() -> evidenceService.uploadEvidence(claimId, file, uploader))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("File type not accepted");
    }

    @Test
    void testUploadEvidence_NullContentType_ThrowsBusiness() {
        MockMultipartFile file = new MockMultipartFile("file", "photo.jpg", null, new byte[]{0});
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));

        assertThatThrownBy(() -> evidenceService.uploadEvidence(claimId, file, uploader))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void testUploadEvidence_FileTooLarge_ThrowsBusiness() {
        byte[] largeContent = new byte[10 * 1024 * 1024 + 1];
        MockMultipartFile file = new MockMultipartFile(
                "file", "big.jpg", "image/jpeg", largeContent);
        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));

        assertThatThrownBy(() -> evidenceService.uploadEvidence(claimId, file, uploader))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("10MB");
    }

    @Test
    void testUploadEvidence_ClaimNotFound_ThrowsNotFound() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "photo.jpg", "image/jpeg", new byte[]{1});
        when(claimRepository.findById(claimId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> evidenceService.uploadEvidence(claimId, file, uploader))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void testListEvidence_ReturnsMappedResponses() {
        Evidence e = Evidence.builder().id(evidenceId).claim(claim)
                .fileName("photo.jpg").fileType("image/jpeg").fileSize(100L)
                .storagePath("/tmp/p.jpg").uploadedAt(OffsetDateTime.now()).build();

        when(claimRepository.findById(claimId)).thenReturn(Optional.of(claim));
        when(evidenceRepository.findByClaimId(claimId)).thenReturn(List.of(e));

        List<EvidenceResponse> result = evidenceService.listEvidence(claimId);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).fileName()).isEqualTo("photo.jpg");
    }

    @Test
    void testListEvidence_ClaimNotFound_ThrowsNotFound() {
        when(claimRepository.findById(claimId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> evidenceService.listEvidence(claimId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void testGetFileName_Found_ReturnsName() {
        Evidence e = Evidence.builder().id(evidenceId).claim(claim)
                .fileName("photo.jpg").fileType("image/jpeg").fileSize(100L)
                .storagePath("/tmp/p.jpg").uploadedAt(OffsetDateTime.now()).build();

        when(evidenceRepository.findByIdAndClaimId(evidenceId, claimId)).thenReturn(Optional.of(e));

        String name = evidenceService.getFileName(claimId, evidenceId);
        assertThat(name).isEqualTo("photo.jpg");
    }

    @Test
    void testGetFileName_NotFound_ReturnsDefault() {
        when(evidenceRepository.findByIdAndClaimId(evidenceId, claimId)).thenReturn(Optional.empty());

        String name = evidenceService.getFileName(claimId, evidenceId);
        assertThat(name).isEqualTo("evidence");
    }

    @Test
    void testDownloadEvidence_EvidenceNotFound_ThrowsNotFound() {
        when(evidenceRepository.findByIdAndClaimId(evidenceId, claimId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> evidenceService.downloadEvidence(claimId, evidenceId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
