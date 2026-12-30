package com.allianz.claims.service;

import com.allianz.claims.api.dto.response.EvidenceResponse;
import com.allianz.claims.domain.entity.Claim;
import com.allianz.claims.domain.entity.Evidence;
import com.allianz.claims.domain.entity.User;
import com.allianz.claims.domain.enums.ActivityEventType;
import com.allianz.claims.exception.BusinessException;
import com.allianz.claims.exception.ResourceNotFoundException;
import com.allianz.claims.repository.ClaimRepository;
import com.allianz.claims.repository.EvidenceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class EvidenceService {

    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/jpeg", "image/png", "image/gif", "image/webp", "application/pdf"
    );

    private final EvidenceRepository evidenceRepository;
    private final ClaimRepository claimRepository;
    private final ActivityService activityService;

    @Value("${app.file-storage.upload-dir:./uploads}")
    private String uploadDir;

    @Transactional
    public EvidenceResponse uploadEvidence(UUID claimId, MultipartFile file, User currentUser) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_TYPES.contains(contentType)) {
            throw new BusinessException("File type not accepted. Allowed: JPEG, PNG, GIF, WEBP, PDF");
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException("File exceeds the 10MB size limit");
        }

        String storagePath = storeFile(claimId, file);

        Evidence evidence = Evidence.builder()
                .claim(claim)
                .fileName(file.getOriginalFilename())
                .fileType(contentType)
                .fileSize(file.getSize())
                .storagePath(storagePath)
                .build();

        evidence = evidenceRepository.save(evidence);

        activityService.recordEvent(claim, ActivityEventType.EVIDENCE_UPLOADED, currentUser,
                "Evidence uploaded: " + file.getOriginalFilename());

        return toResponse(evidence);
    }

    @Transactional(readOnly = true)
    public List<EvidenceResponse> listEvidence(UUID claimId) {
        claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));
        return evidenceRepository.findByClaimId(claimId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Resource downloadEvidence(UUID claimId, UUID evidenceId) {
        Evidence evidence = evidenceRepository.findByIdAndClaimId(evidenceId, claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Evidence not found: " + evidenceId));
        try {
            Path path = Paths.get(evidence.getStoragePath());
            Resource resource = new UrlResource(path.toUri());
            if (!resource.exists()) {
                throw new ResourceNotFoundException("Evidence file not found on disk");
            }
            return resource;
        } catch (IOException e) {
            throw new ResourceNotFoundException("Evidence file could not be read");
        }
    }

    public String getFileName(UUID claimId, UUID evidenceId) {
        return evidenceRepository.findByIdAndClaimId(evidenceId, claimId)
                .map(Evidence::getFileName)
                .orElse("evidence");
    }

    private String storeFile(UUID claimId, MultipartFile file) {
        try {
            Path uploadPath = Paths.get(uploadDir, claimId.toString());
            Files.createDirectories(uploadPath);
            String fileName = UUID.randomUUID() + "_" + file.getOriginalFilename();
            Path targetPath = uploadPath.resolve(fileName);
            Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);
            return targetPath.toString();
        } catch (IOException e) {
            log.error("Failed to store file for claim {}: {}", claimId, e.getMessage());
            throw new BusinessException("Failed to store uploaded file");
        }
    }

    private EvidenceResponse toResponse(Evidence evidence) {
        String downloadUrl = "/api/v1/claims/" + evidence.getClaim().getId()
                + "/evidence/" + evidence.getId() + "/download";
        return new EvidenceResponse(
                evidence.getId(),
                evidence.getClaim().getId(),
                evidence.getFileName(),
                evidence.getFileType(),
                evidence.getFileSize(),
                downloadUrl,
                evidence.getUploadedAt()
        );
    }
}
