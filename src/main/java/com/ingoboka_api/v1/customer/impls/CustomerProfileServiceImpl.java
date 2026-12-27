package com.ingoboka_api.v1.customer.impls;

import com.ingoboka_api.v1.common.enums.ConsentType;
import com.ingoboka_api.v1.common.enums.KycStatus;
import com.ingoboka_api.v1.common.exception.BusinessException;
import com.ingoboka_api.v1.common.requests.CreateDependantRequest;
import com.ingoboka_api.v1.common.requests.FrontendConsentRequest;
import com.ingoboka_api.v1.common.requests.GrantConsentRequest;
import com.ingoboka_api.v1.common.requests.ReviewKycRequest;
import com.ingoboka_api.v1.common.requests.SaveNeedsAssessmentPreferencesRequest;
import com.ingoboka_api.v1.common.requests.UpdateCitizenAccountRequest;
import com.ingoboka_api.v1.common.requests.UpdateCitizenProfileRequest;
import com.ingoboka_api.v1.common.requests.UpdateDependantRequest;
import com.ingoboka_api.v1.common.responses.CitizenAccountResponse;
import com.ingoboka_api.v1.common.responses.CitizenProfileResponse;
import com.ingoboka_api.v1.common.responses.ConsentResponse;
import com.ingoboka_api.v1.common.responses.DependantResponse;
import com.ingoboka_api.v1.common.responses.NeedsAssessmentPreferencesResponse;
import com.ingoboka_api.v1.common.responses.PageResponse;
import com.ingoboka_api.v1.common.security.IngobokaUserDetails;
import com.ingoboka_api.v1.common.security.SecurityUtils;
import com.ingoboka_api.v1.common.util.CountryCodes;
import com.ingoboka_api.v1.common.util.HashUtils;
import com.ingoboka_api.v1.common.util.PaginationUtils;
import com.ingoboka_api.v1.customer.models.CitizenProfile;
import com.ingoboka_api.v1.customer.models.Consent;
import com.ingoboka_api.v1.customer.models.Dependant;
import com.ingoboka_api.v1.customer.repositories.CitizenProfileRepository;
import com.ingoboka_api.v1.customer.repositories.ConsentRepository;
import com.ingoboka_api.v1.customer.repositories.DependantRepository;
import com.ingoboka_api.v1.customer.services.CustomerProfileService;
import com.ingoboka_api.v1.enrollment.services.NeedsAssessmentRecommendationService;
import com.ingoboka_api.v1.identity.repositories.UserRepository;
import com.ingoboka_api.v1.identity.models.User;
import com.ingoboka_api.v1.identity.services.EmailReverificationService;
import com.ingoboka_api.v1.messaging.services.NotificationTemplateService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CustomerProfileServiceImpl implements CustomerProfileService {
    private final com.ingoboka_api.v1.common.config.DemoMode demoMode;
    private final com.ingoboka_api.v1.audit.services.AuditComplianceService consentAudit;

    private static final int MAX_DEPENDANT_AGE = 18;

    private final CitizenProfileRepository citizenProfileRepository;
    private final DependantRepository dependantRepository;
    private final ConsentRepository consentRepository;
    private final UserRepository userRepository;
    private final NotificationTemplateService notificationTemplateService;
    private final NeedsAssessmentRecommendationService needsAssessmentRecommendationService;
    private final EmailReverificationService emailReverificationService;

    @Override
    @Transactional(readOnly = true)
    public CitizenProfileResponse getMyProfile() {
        return toResponse(requireMyProfile());
    }

    @Override
    @Transactional
    public CitizenProfileResponse updateMyProfile(UpdateCitizenProfileRequest request) {
        IngobokaUserDetails user = SecurityUtils.currentUser();
        CitizenProfile profile = citizenProfileRepository
                .findByUserId(user.getUserId())
                .orElseGet(() -> createEmptyProfile(user.getUserId()));

        if (request.getNationalId() != null && !request.getNationalId().isBlank()) {
            String hash = HashUtils.sha256(request.getNationalId());
            if (hash != null
                    && citizenProfileRepository.existsByNationalIdHash(hash)
                    && !hash.equals(profile.getNationalIdHash())) {
                throw new BusinessException("National ID is already registered");
            }
            profile.setNationalIdHash(hash);
        }

        profile.setDateOfBirth(request.getDateOfBirth());
        if (request.getGender() != null) {
            profile.setGender(request.getGender());
        }
        if (request.getAddressLine() != null) {
            profile.setAddressLine(request.getAddressLine());
        }
        if (request.getDistrict() != null) {
            profile.setDistrict(request.getDistrict());
        }
        if (request.getCountry() != null) {
            profile.setCountry(CountryCodes.normalizeRwandaAware(request.getCountry()));
        }
        if (request.getOccupation() != null) {
            profile.setOccupation(request.getOccupation());
        }
        if (request.getPreferredLanguage() != null) {
            profile.setPreferredLanguage(request.getPreferredLanguage());
        }
        profile.setUpdatedAt(Instant.now());
        return toResponse(citizenProfileRepository.save(profile));
    }

    @Override
    @Transactional
    public CitizenAccountResponse updateMyAccount(UpdateCitizenAccountRequest request) {
        IngobokaUserDetails current = SecurityUtils.currentUser();
        User user = userRepository
                .findWithDetailsById(current.getUserId())
                .orElseThrow(() -> new BusinessException("User not found"));

        if (request.getEmail() == null || request.getEmail().isBlank()) {
            throw new BusinessException("Email is required");
        }

        boolean emailChanged = !request.getEmail().equalsIgnoreCase(user.getEmail());
        if (emailChanged) {
            emailReverificationService.applyEmailChange(user, request.getEmail());
            user = userRepository
                    .findWithDetailsById(user.getId())
                    .orElseThrow(() -> new BusinessException("User not found"));
        }

        return CitizenAccountResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .phoneNumber(user.getPhoneNumber())
                .status(user.getStatus().name())
                .emailVerified(user.isEmailVerified())
                .requiresEmailVerification(!user.isEmailVerified())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DependantResponse> listMyDependants(int page, int size) {
        CitizenProfile profile = requireMyProfile();
        Page<Dependant> result = dependantRepository.findByCitizenProfileIdOrderByCreatedAtDesc(
                profile.getId(), PaginationUtils.toPageable(page, size));
        return PageResponse.from(result.map(this::toDependantResponse));
    }

    @Override
    @Transactional
    public DependantResponse addDependant(CreateDependantRequest request) {
        validateDependantAge(request.getDateOfBirth());
        CitizenProfile profile = requireMyProfile();
        Instant now = Instant.now();
        Dependant dependant = new Dependant();
        dependant.setId(UUID.randomUUID());
        dependant.setCitizenProfileId(profile.getId());
        dependant.setFirstName(request.getFirstName());
        dependant.setLastName(request.getLastName());
        dependant.setRelationship(request.getRelationship());
        dependant.setDateOfBirth(request.getDateOfBirth());
        if (request.getNationalId() != null && !request.getNationalId().isBlank()) {
            dependant.setNationalIdHash(HashUtils.sha256(request.getNationalId()));
        }
        dependant.setCreatedAt(now);
        dependant.setUpdatedAt(now);
        return toDependantResponse(dependantRepository.save(dependant));
    }

    @Override
    @Transactional
    public DependantResponse updateDependant(UUID dependantId, UpdateDependantRequest request) {
        validateDependantAge(request.getDateOfBirth());
        CitizenProfile profile = requireMyProfile();
        Dependant dependant = dependantRepository
                .findById(dependantId)
                .orElseThrow(() -> new BusinessException("Dependant not found"));
        if (!profile.getId().equals(dependant.getCitizenProfileId())) {
            throw new BusinessException("Access denied");
        }
        dependant.setFirstName(request.getFirstName());
        dependant.setLastName(request.getLastName());
        dependant.setRelationship(request.getRelationship());
        dependant.setDateOfBirth(request.getDateOfBirth());
        if (request.getNationalId() != null && !request.getNationalId().isBlank()) {
            dependant.setNationalIdHash(HashUtils.sha256(request.getNationalId()));
        }
        dependant.setUpdatedAt(Instant.now());
        return toDependantResponse(dependantRepository.save(dependant));
    }

    @Override
    @Transactional
    public void removeDependant(UUID dependantId) {
        CitizenProfile profile = requireMyProfile();
        Dependant dependant = dependantRepository
                .findById(dependantId)
                .orElseThrow(() -> new BusinessException("Dependant not found"));
        if (!profile.getId().equals(dependant.getCitizenProfileId())) {
            throw new BusinessException("Access denied");
        }
        dependantRepository.delete(dependant);
    }

    @Override
    @Transactional
    public ConsentResponse grantConsent(GrantConsentRequest request, String ipAddress) {
        IngobokaUserDetails user = SecurityUtils.currentUser();
        // Flush revoke before insert — Hibernate otherwise inserts first and hits
        // idx_consents_active_user_type (one active consent per user + type).
        consentRepository
                .findByUserIdAndConsentTypeAndGrantedTrueAndRevokedAtIsNull(
                        user.getUserId(), request.getConsentType())
                .ifPresent(existing -> {
                    existing.setGranted(false);
                    existing.setRevokedAt(Instant.now());
                    consentRepository.saveAndFlush(existing);
                });

        Instant now = Instant.now();
        Consent consent = new Consent();
        consent.setId(UUID.randomUUID());
        consent.setUserId(user.getUserId());
        consent.setConsentType(request.getConsentType());
        consent.setVersion(request.getVersion());
        consent.setGranted(true);
        consent.setGrantedAt(now);
        consentAudit.log("CONSENT_GRANTED", "CONSENT", consent.getId(), request.getConsentType().name());
        consent.setCreatedAt(now);
        return toConsentResponse(consentRepository.save(consent));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ConsentResponse> listMyConsents(int page, int size) {
        Page<Consent> result = consentRepository.findByUserIdOrderByGrantedAtDesc(
                SecurityUtils.currentUser().getUserId(),
                PaginationUtils.toPageable(page, size, "grantedAt"));
        return PageResponse.from(result.map(this::toConsentResponse));
    }

    @Override
    @Transactional
    public void revokeConsent(ConsentType consentType) {
        Consent consent = consentRepository
                .findByUserIdAndConsentTypeAndGrantedTrueAndRevokedAtIsNull(
                        SecurityUtils.currentUser().getUserId(), consentType)
                .orElseThrow(() -> new BusinessException("Active consent not found"));
        consent.setGranted(false);
        consent.setRevokedAt(Instant.now());
        consentAudit.log("CONSENT_WITHDRAWN", "CONSENT", consent.getId(), consent.getConsentType().name());
        consentRepository.save(consent);
    }

    @Override
    @Transactional(readOnly = true)
    public CitizenProfile requireProfileForUser(UUID userId) {
        return citizenProfileRepository
                .findByUserId(userId)
                .orElseThrow(() -> new BusinessException("Citizen profile is required before enrollment"));
    }

    @Override
    @Transactional(readOnly = true)
    public Consent requireActiveConsent(UUID userId, UUID consentId) {
        Consent consent = consentRepository
                .findByIdAndUserId(consentId, userId)
                .orElseThrow(() -> new BusinessException("Consent not found"));
        if (!consent.isGranted() || consent.getRevokedAt() != null) {
            throw new BusinessException("Active consent is required to submit an application");
        }
        if (consent.getConsentType() != ConsentType.TERMS_OF_SERVICE
                && consent.getConsentType() != ConsentType.DATA_PROCESSING) {
            throw new BusinessException("Application requires terms and data-processing consent");
        }
        return consent;
    }

    private CitizenProfile requireMyProfile() {
        return citizenProfileRepository
                .findByUserId(SecurityUtils.currentUser().getUserId())
                .orElseThrow(() -> new BusinessException("Citizen profile not found. Complete your profile first."));
    }

    private CitizenProfile createEmptyProfile(UUID userId) {
        Instant now = Instant.now();
        CitizenProfile profile = new CitizenProfile();
        profile.setId(UUID.randomUUID());
        profile.setUserId(userId);
        profile.setCountry("RW");
        profile.setPreferredLanguage("en");
        profile.setKycStatus(KycStatus.PENDING);
        profile.setCreatedAt(now);
        profile.setUpdatedAt(now);
        return profile;
    }

    private CitizenProfileResponse toResponse(CitizenProfile profile) {
        return CitizenProfileResponse.builder()
                .id(profile.getId())
                .userId(profile.getUserId())
                .dateOfBirth(profile.getDateOfBirth())
                .gender(profile.getGender())
                .addressLine(profile.getAddressLine())
                .district(profile.getDistrict())
                .country(profile.getCountry())
                .occupation(profile.getOccupation())
                .preferredLanguage(profile.getPreferredLanguage())
                .kycStatus(profile.getKycStatus())
                .createdAt(profile.getCreatedAt())
                .updatedAt(profile.getUpdatedAt())
                .build();
    }

    private DependantResponse toDependantResponse(Dependant dependant) {
        return DependantResponse.builder()
                .id(dependant.getId())
                .firstName(dependant.getFirstName())
                .lastName(dependant.getLastName())
                .relationship(dependant.getRelationship())
                .dateOfBirth(dependant.getDateOfBirth())
                .createdAt(dependant.getCreatedAt())
                .build();
    }

    private ConsentResponse toConsentResponse(Consent consent) {
        return ConsentResponse.builder()
                .id(consent.getId())
                .consentType(consent.getConsentType())
                .version(consent.getVersion())
                .granted(consent.isGranted())
                .grantedAt(consent.getGrantedAt())
                .revokedAt(consent.getRevokedAt())
                .build();
    }

    @Override
    @Transactional
    public CitizenProfileResponse reviewKyc(ReviewKycRequest request) {
        CitizenProfile profile = citizenProfileRepository
                .findById(request.getCitizenProfileId())
                .orElseThrow(() -> new BusinessException("Citizen profile not found"));
        KycStatus previous = profile.getKycStatus();
        profile.setKycStatus(request.getStatus());
        profile.setUpdatedAt(Instant.now());
        citizenProfileRepository.save(profile);
        if (request.getStatus() == KycStatus.VERIFIED && previous != KycStatus.VERIFIED) {
            userRepository.findById(profile.getUserId()).ifPresent(user -> notificationTemplateService.notifyAllChannels(
                    user.getId(),
                    null,
                    "KYC_APPROVED",
                    user.getEmail(),
                    user.getPhoneNumber(),
                    Map.of("fullName", user.getFirstName() + " " + user.getLastName())));
        }
        return toResponse(profile);
    }

    @Override
    @Transactional
    public CitizenProfileResponse submitKyc() {
        CitizenProfile profile = requireMyProfile();
        if (profile.getNationalIdHash() == null || profile.getNationalIdHash().isBlank()) {
            throw new BusinessException("National ID is required before KYC submission");
        }
        if (profile.getKycStatus() == KycStatus.SUBMITTED || profile.getKycStatus() == KycStatus.VERIFIED) {
            return toResponse(profile);
        }
        profile.setKycStatus(KycStatus.SUBMITTED);
        profile.setUpdatedAt(Instant.now());
        return toResponse(citizenProfileRepository.save(profile));
    }

    @Override
    @Transactional
    public ConsentResponse grantFrontendConsent(FrontendConsentRequest request, String ipAddress) {
        if (!request.isPrivacyAccepted() || !request.isTermsAccepted() || !request.isDataProcessing()
                || (demoMode.enabled() && !request.isDemoAcknowledged())
                || !("rw".equals(request.getLanguage()) || "en".equals(request.getLanguage()))) {
            throw new BusinessException("Required acknowledgements missing");
        }
        String version = "web-v1-" + request.getLanguage() + (demoMode.enabled() ? "-demo" : "");
        GrantConsentRequest privacy = new GrantConsentRequest();
        privacy.setConsentType(ConsentType.PRIVACY_POLICY);
        privacy.setVersion(version);
        ConsentResponse last = grantConsent(privacy, null);
        if (request.isTermsAccepted()) {
            GrantConsentRequest terms = new GrantConsentRequest();
            terms.setConsentType(ConsentType.TERMS_OF_SERVICE);
            terms.setVersion(version);
            last = grantConsent(terms, ipAddress);
        }
        if (request.isDataProcessing()) {
            GrantConsentRequest data = new GrantConsentRequest();
            data.setConsentType(ConsentType.DATA_PROCESSING);
            data.setVersion(version);
            last = grantConsent(data, ipAddress);
        }
        if (request.isMarketing()) {
            GrantConsentRequest marketing = new GrantConsentRequest();
            marketing.setConsentType(ConsentType.MARKETING);
            marketing.setVersion(version);
            last = grantConsent(marketing, ipAddress);
        }
        if (last == null) {
            throw new BusinessException("At least one consent flag must be true");
        }
        return last;
    }

    @Override
    @Transactional(readOnly = true)
    public NeedsAssessmentPreferencesResponse getNeedsAssessmentPreferences() {
        CitizenProfile profile = requireMyProfile();
        return toNeedsAssessmentResponse(profile);
    }

    @Override
    @Transactional
    public NeedsAssessmentPreferencesResponse saveNeedsAssessmentPreferences(
            SaveNeedsAssessmentPreferencesRequest request) {
        CitizenProfile profile = requireMyProfile();
        Map<String, Object> preferences = new HashMap<>();
        if (request.getOccupation() != null) {
            preferences.put("occupation", request.getOccupation());
        }
        if (request.getIncomeRange() != null) {
            preferences.put("incomeRange", request.getIncomeRange());
        }
        if (request.getDependents() != null) {
            preferences.put("dependents", request.getDependents());
        }
        if (request.getPrimaryRisk() != null) {
            preferences.put("primaryRisk", request.getPrimaryRisk());
        }
        if (request.getPaymentPreference() != null) {
            preferences.put("paymentPreference", request.getPaymentPreference());
        }
        if (request.getSmartphoneAccess() != null) {
            preferences.put("smartphoneAccess", request.getSmartphoneAccess());
        }
        if (request.getAnswers() != null) {
            preferences.put("answers", request.getAnswers());
        }
        profile.setNeedsAssessmentPreferences(preferences);
        profile.setNeedsAssessmentCompletedAt(Instant.now());
        profile.setUpdatedAt(Instant.now());
        citizenProfileRepository.save(profile);
        return toNeedsAssessmentResponse(profile);
    }

    private NeedsAssessmentPreferencesResponse toNeedsAssessmentResponse(CitizenProfile profile) {
        var builder = NeedsAssessmentPreferencesResponse.builder()
                .completed(profile.getNeedsAssessmentCompletedAt() != null)
                .completedAt(profile.getNeedsAssessmentCompletedAt())
                .preferences(profile.getNeedsAssessmentPreferences());
        if (profile.getNeedsAssessmentCompletedAt() != null
                && profile.getNeedsAssessmentPreferences() != null
                && !profile.getNeedsAssessmentPreferences().isEmpty()) {
            var recommendation = needsAssessmentRecommendationService.recommendFromPreferences(
                    profile.getNeedsAssessmentPreferences());
            builder
                    .recommendedCategories(recommendation.recommendedCategories())
                    .recommendedProducts(recommendation.recommendedProducts());
        }
        return builder.build();
    }

    private void validateDependantAge(LocalDate dateOfBirth) {
        if (dateOfBirth == null) {
            return;
        }
        int age = Period.between(dateOfBirth, LocalDate.now()).getYears();
        if (age >= MAX_DEPENDANT_AGE) {
            throw new BusinessException("Dependants must be under 18 years old");
        }
    }
}
