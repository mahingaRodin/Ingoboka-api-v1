package com.ingoboka_api.v1.identity.seeders;

import com.ingoboka_api.v1.claim.models.Claim;
import com.ingoboka_api.v1.claim.models.ClaimStatusHistory;
import com.ingoboka_api.v1.claim.repositories.ClaimRepository;
import com.ingoboka_api.v1.claim.repositories.ClaimStatusHistoryRepository;
import com.ingoboka_api.v1.common.enums.ApplicationStatus;
import com.ingoboka_api.v1.common.enums.ClaimStatus;
import com.ingoboka_api.v1.common.enums.ConsentType;
import com.ingoboka_api.v1.common.enums.KycStatus;
import com.ingoboka_api.v1.common.enums.OrganizationType;
import com.ingoboka_api.v1.common.enums.PolicyStatus;
import com.ingoboka_api.v1.common.enums.PremiumFrequency;
import com.ingoboka_api.v1.common.enums.ProductStatus;
import com.ingoboka_api.v1.common.enums.UserStatus;
import com.ingoboka_api.v1.customer.models.CitizenProfile;
import com.ingoboka_api.v1.customer.models.Consent;
import com.ingoboka_api.v1.customer.repositories.CitizenProfileRepository;
import com.ingoboka_api.v1.customer.repositories.ConsentRepository;
import com.ingoboka_api.v1.enrollment.models.PolicyApplication;
import com.ingoboka_api.v1.enrollment.repositories.PolicyApplicationRepository;
import com.ingoboka_api.v1.identity.models.Organization;
import com.ingoboka_api.v1.identity.models.Role;
import com.ingoboka_api.v1.identity.models.RoleCodes;
import com.ingoboka_api.v1.identity.models.User;
import com.ingoboka_api.v1.identity.repositories.OrganizationRepository;
import com.ingoboka_api.v1.identity.repositories.RoleRepository;
import com.ingoboka_api.v1.identity.repositories.UserRepository;
import com.ingoboka_api.v1.identity.services.OrganizationManagementService;
import com.ingoboka_api.v1.partner.models.PartnerProfile;
import com.ingoboka_api.v1.partner.repositories.PartnerProfileRepository;
import com.ingoboka_api.v1.policy.models.Policy;
import com.ingoboka_api.v1.policy.repositories.PolicyRepository;
import com.ingoboka_api.v1.product.models.InsuranceProduct;
import com.ingoboka_api.v1.product.models.ProductBenefit;
import com.ingoboka_api.v1.product.models.ProductExclusion;
import com.ingoboka_api.v1.product.models.ProductDocument;
import com.ingoboka_api.v1.product.models.ProductFaq;
import com.ingoboka_api.v1.product.models.ProductPlan;
import com.ingoboka_api.v1.product.repositories.InsuranceProductRepository;
import com.ingoboka_api.v1.product.repositories.ProductBenefitRepository;
import com.ingoboka_api.v1.product.repositories.ProductExclusionRepository;
import com.ingoboka_api.v1.product.repositories.ProductDocumentRepository;
import com.ingoboka_api.v1.product.repositories.ProductFaqRepository;
import com.ingoboka_api.v1.product.repositories.ProductPlanRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@Profile({"docker", "test"})
@RequiredArgsConstructor
public class DemoDataSeeder implements ApplicationRunner {

    private final com.ingoboka_api.v1.common.config.DemoMode demoMode;

    private static final String DEMO_ORG_CODE = "DEMO_INSURER";
    @Value("${DEMO_PASSWORD:}")
    private String demoPassword;
    private static final String DEMO_HERO_IMAGE_URL =
            "https://images.unsplash.com/photo-1454165804606-c3d57bc86b40?w=800&q=80";
    @Value("${ingoboka.platform.frontend-base-url:http://localhost:3301}")
    private String frontendBaseUrl;

    private final OrganizationRepository organizationRepository;
    private final OrganizationManagementService organizationManagementService;
    private final PartnerProfileRepository partnerProfileRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final CitizenProfileRepository citizenProfileRepository;
    private final ConsentRepository consentRepository;
    private final InsuranceProductRepository productRepository;
    private final ProductPlanRepository planRepository;
    private final ProductBenefitRepository benefitRepository;
    private final ProductExclusionRepository exclusionRepository;
    private final ProductFaqRepository productFaqRepository;
    private final ProductDocumentRepository productDocumentRepository;
    private final PolicyApplicationRepository applicationRepository;
    private final PolicyRepository policyRepository;
    private final com.ingoboka_api.v1.billing.repositories.PaymentRepository payments;
    private final ClaimRepository claimRepository;
    private final ClaimStatusHistoryRepository claimStatusHistoryRepository;

    @Value("${ingoboka.seed.demo.enabled:false}")
    private boolean seedEnabled;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!seedEnabled) {
            return;
        }
        demoMode.requireDemo();
        if (demoPassword.length() < 12) throw new IllegalStateException("Set DEMO_PASSWORD (12+ characters)");
        if (organizationRepository.findByCode(DEMO_ORG_CODE).isPresent()) {
            return;
        }

        Instant now = Instant.now();
        Organization org = organizationManagementService.createOrganization(
                "Ingoboka Demo Insurance Provider (fictional)", DEMO_ORG_CODE, OrganizationType.INSURER);
        savePartnerProfile(org.getId(), now);

        saveStaff(
                org,
                "eric@demo.invalid",
                "+250788000001",
                "Eric",
                "Mukamana",
                RoleCodes.PARTNER_ADMIN,
                now);
        saveStaff(
                org,
                "claims@demo.invalid",
                "+250788000002",
                "Claire",
                "Uwase",
                RoleCodes.CLAIMS_OFFICER,
                now);
        saveStaff(
                org,
                "agent@demo.invalid",
                "+250788000099",
                "Alex",
                "Agent",
                RoleCodes.AGENT,
                now);

        User citizen = saveCitizen(now);
        CitizenProfile profile = citizenProfileRepository
                .findByUserId(citizen.getId())
                .orElseThrow();

        saveConsent(citizen.getId(), now, ConsentType.TERMS_OF_SERVICE);
        saveConsent(citizen.getId(), now, ConsentType.PRIVACY_POLICY);
        Consent consent = saveConsent(citizen.getId(), now, ConsentType.DATA_PROCESSING);
        InsuranceProduct product = saveProduct(org.getId(), now);
        ProductPlan monthlyPlan = savePlan(product.getId(), "PA-MONTHLY", "Monthly Plan", PremiumFrequency.MONTHLY, 500, now);
        savePlan(product.getId(), "PA-DAILY", "Daily Plan", PremiumFrequency.DAILY, 150, now);
        savePlan(product.getId(), "PA-WEEKLY", "Weekly Plan", PremiumFrequency.WEEKLY, 350, now);
        saveProductFaq(product.getId(), now);
        saveProductDocument(product.getId(), now);

        InsuranceProduct hospitalCash = saveHospitalCashProduct(org.getId(), now);
        saveHospitalCashPlan(hospitalCash.getId(), now);

        PolicyApplication application = saveApplication(profile, org.getId(), monthlyPlan, consent.getId(), now);
        Policy policy = savePolicy(application, profile, monthlyPlan, now);
        var payment = new com.ingoboka_api.v1.billing.models.Payment();
        payment.setId(UUID.randomUUID());
        payment.setOrganizationId(org.getId());
        payment.setPolicyId(policy.getId());
        payment.setCitizenProfileId(profile.getId());
        payment.setAmount(policy.getPremiumAmount());
        payment.setStatus(com.ingoboka_api.v1.common.enums.PaymentStatus.SUCCESS);
        payment.setProviderReference("DEMO-" + UUID.randomUUID());
        payment.setIdempotencyKey(UUID.randomUUID().toString());
        payment.setInitiatedAt(now.minusSeconds(86401));
        payment.setCompletedAt(now.minusSeconds(86400));
        payments.save(payment);
        var unpaid = saveApplication(profile, org.getId(), monthlyPlan, consent.getId(), now);
        var pendingPolicy = savePolicy(unpaid, profile, monthlyPlan, now);
        pendingPolicy.setStatus(PolicyStatus.PENDING_PAYMENT);
        pendingPolicy.setStartDate(null);
        pendingPolicy.setEndDate(null);
        policyRepository.save(pendingPolicy);
        for (ClaimStatus status : java.util.List.of(ClaimStatus.SUBMITTED, ClaimStatus.UNDER_REVIEW,
                ClaimStatus.INFORMATION_REQUIRED, ClaimStatus.APPROVED, ClaimStatus.REJECTED)) {
            saveClaim(policy, profile, org.getId(), now, status);
        }
        var pending = saveApplication(profile, org.getId(), monthlyPlan, consent.getId(), now);
        pending.setStatus(ApplicationStatus.SUBMITTED);
        pending.setReviewedAt(null);
        applicationRepository.save(pending);
        log.info("Synthetic demonstration records created");
    }

    private void savePartnerProfile(UUID orgId, Instant now) {
        PartnerProfile profile = new PartnerProfile();
        profile.setId(UUID.randomUUID());
        profile.setOrganizationId(orgId);
        profile.setRegistrationNumber("DEMO-REG-001");
        profile.setContactEmail("contact@demo.invalid");
        profile.setContactPhone("+250788000000");
        profile.setCountry("RW");
        profile.setCreatedAt(now);
        profile.setUpdatedAt(now);
        partnerProfileRepository.save(profile);
    }

    private User saveStaff(
            Organization org,
            String email,
            String phone,
            String firstName,
            String lastName,
            String roleCode,
            Instant now) {
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalStateException("Demo staff account already exists outside the fixture");
        }

        Role role = roleRepository
                .findByCode(roleCode)
                .orElseThrow(() -> new IllegalStateException("Role missing: " + roleCode));

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setOrganization(org);
        user.setEmail(email.trim().toLowerCase());
        user.setPhoneNumber(phone);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setPasswordHash(passwordEncoder.encode(demoPassword));
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerified(true);
        user.setPhoneVerified(true);
        user.setMustChangePassword(false);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        user.getRoles().add(role);
        return userRepository.save(user);
    }

    private User saveCitizen(Instant now) {
        String phone = "+250780000001";
        if (userRepository.existsByPhoneNumber(phone)) {
            throw new IllegalStateException("Demo citizen already exists outside the fixture");
        }

        Role citizenRole = roleRepository
                .findByCode(RoleCodes.CITIZEN)
                .orElseThrow(() -> new IllegalStateException("CITIZEN role missing"));

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("citizen@demo.invalid");
        user.setPhoneNumber(phone);
        user.setFirstName("Demo");
        user.setLastName("Citizen A");
        user.setPasswordHash(passwordEncoder.encode(demoPassword));
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerified(true);
        user.setPhoneVerified(true);
        user.setMustChangePassword(false);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        user.getRoles().add(citizenRole);
        userRepository.save(user);

        CitizenProfile profile = new CitizenProfile();
        profile.setId(UUID.randomUUID());
        profile.setUserId(user.getId());
        profile.setDateOfBirth(LocalDate.of(1995, 3, 15));
        profile.setCountry("RW");
        profile.setOccupation("Market vendor");
        profile.setPreferredLanguage("rw");
        profile.setKycStatus(KycStatus.VERIFIED);
        profile.setCreatedAt(now);
        profile.setUpdatedAt(now);
        citizenProfileRepository.save(profile);
        return user;
    }

    private Consent saveConsent(UUID userId, Instant now, ConsentType type) {
        Consent consent = new Consent();
        consent.setId(UUID.randomUUID());
        consent.setUserId(userId);
        consent.setConsentType(type);
        consent.setVersion("fixture-demo-rw-v1");
        consent.setGranted(true);
        consent.setGrantedAt(now);
        consent.setCreatedAt(now);
        return consentRepository.save(consent);
    }

    private InsuranceProduct saveProduct(UUID orgId, Instant now) {
        InsuranceProduct product = new InsuranceProduct();
        product.setId(UUID.randomUUID());
        product.setOrganizationId(orgId);
        product.setCode("PA-MICRO");
        product.setName("Personal Accident Micro");
        product.setDescription("Affordable accident protection for informal workers. DEMO/SANDBOX only.");
        product.setCategory("PERSONAL_ACCIDENT");
        product.setStatus(ProductStatus.PUBLISHED);
        product.setHeroImageKey(DEMO_HERO_IMAGE_URL);
        product.setPublishedAt(now);
        product.setCreatedAt(now);
        product.setUpdatedAt(now);
        return productRepository.save(product);
    }

    /** DEMO/SANDBOX Hospital Cash — fixed daily benefit, not commercial insurance. */
    private InsuranceProduct saveHospitalCashProduct(UUID orgId, Instant now) {
        InsuranceProduct product = new InsuranceProduct();
        product.setId(UUID.randomUUID());
        product.setOrganizationId(orgId);
        product.setCode("HC-DEMO");
        product.setName("Hospital Cash Protection");
        product.setDescription(
                "DEMO/SANDBOX: 2,000 RWF/day hospital cash, max 30 days, 500 RWF/week. Not commercial insurance.");
        product.setCategory("HOSPITAL_CASH");
        product.setStatus(ProductStatus.PUBLISHED);
        product.setHeroImageKey(DEMO_HERO_IMAGE_URL);
        product.setPublishedAt(now);
        product.setCreatedAt(now);
        product.setUpdatedAt(now);
        return productRepository.save(product);
    }

    private ProductPlan saveHospitalCashPlan(UUID productId, Instant now) {
        ProductPlan plan = new ProductPlan();
        plan.setId(UUID.randomUUID());
        plan.setProductId(productId);
        plan.setCode("HC-WEEKLY");
        plan.setName("Weekly 500 RWF");
        plan.setDescription("DEMO: 500 RWF/week. Benefit 2,000 RWF per eligible hospital day, max 30 days.");
        plan.setPremiumAmount(BigDecimal.valueOf(500));
        plan.setPremiumFrequency(PremiumFrequency.WEEKLY);
        plan.setWaitingPeriodDays(14);
        plan.setStatus(ProductStatus.PUBLISHED);
        plan.setCreatedAt(now);
        plan.setUpdatedAt(now);
        planRepository.save(plan);

        ProductBenefit benefit = new ProductBenefit();
        benefit.setId(UUID.randomUUID());
        benefit.setPlanId(plan.getId());
        benefit.setTitle("Daily hospital cash");
        benefit.setDescription("2,000 RWF per eligible hospitalization day, maximum 30 days (DEMO).");
        benefit.setCoverageLimit(BigDecimal.valueOf(60_000));
        benefit.setSortOrder(0);
        benefit.setCreatedAt(now);
        benefitRepository.save(benefit);

        ProductExclusion exclusion = new ProductExclusion();
        exclusion.setId(UUID.randomUUID());
        exclusion.setPlanId(plan.getId());
        exclusion.setTitle("Pre-existing conditions");
        exclusion.setDescription("Conditions diagnosed before waiting period ends.");
        exclusion.setSortOrder(0);
        exclusion.setCreatedAt(now);
        exclusionRepository.save(exclusion);
        return plan;
    }

    private ProductPlan savePlan(
            UUID productId,
            String code,
            String name,
            PremiumFrequency frequency,
            int premium,
            Instant now) {
        ProductPlan plan = new ProductPlan();
        plan.setId(UUID.randomUUID());
        plan.setProductId(productId);
        plan.setCode(code);
        plan.setName(name);
        plan.setDescription("Demo " + name.toLowerCase());
        plan.setPremiumAmount(BigDecimal.valueOf(premium));
        plan.setPremiumFrequency(frequency);
        plan.setWaitingPeriodDays(30);
        plan.setStatus(ProductStatus.PUBLISHED);
        plan.setCreatedAt(now);
        plan.setUpdatedAt(now);
        planRepository.save(plan);

        ProductBenefit benefit = new ProductBenefit();
        benefit.setId(UUID.randomUUID());
        benefit.setPlanId(plan.getId());
        benefit.setTitle("Accident Protection");
        benefit.setDescription("Lump sum benefit for accidental injury or disability.");
        benefit.setCoverageLimit(BigDecimal.valueOf(500_000));
        benefit.setSortOrder(0);
        benefit.setCreatedAt(now);
        benefitRepository.save(benefit);

        ProductExclusion exclusion = new ProductExclusion();
        exclusion.setId(UUID.randomUUID());
        exclusion.setPlanId(plan.getId());
        exclusion.setTitle("Illegal activities");
        exclusion.setDescription("Injuries resulting from illegal activities.");
        exclusion.setSortOrder(0);
        exclusion.setCreatedAt(now);
        exclusionRepository.save(exclusion);
        return plan;
    }

    private void saveProductFaq(UUID productId, Instant now) {
        ProductFaq faq = new ProductFaq();
        faq.setId(UUID.randomUUID());
        faq.setProductId(productId);
        faq.setQuestion("When does my cover start?");
        faq.setAnswer("Illustration only. Confirm activation and the 30-day waiting period with the insurer.");
        faq.setSortOrder(0);
        faq.setCreatedAt(now);
        productFaqRepository.save(faq);
    }

    private void saveProductDocument(UUID productId, Instant now) {
        ProductDocument document = new ProductDocument();
        document.setId(UUID.randomUUID());
        document.setProductId(productId);
        document.setTitle("Demo summary / Incamake y’igerageza");
        document.setFileName("demo-accident.txt");
        document.setObjectKey(frontendBaseUrl + "/demo-accident.txt");
        document.setSortOrder(0);
        document.setCreatedAt(now);
        productDocumentRepository.save(document);
    }

    private PolicyApplication saveApplication(
            CitizenProfile profile,
            UUID orgId,
            ProductPlan plan,
            UUID consentId,
            Instant now) {
        PolicyApplication application = new PolicyApplication();
        application.setId(UUID.randomUUID());
        application.setApplicationReference("APP-DEMO-" + UUID.randomUUID());
        application.setCitizenProfileId(profile.getId());
        application.setOrganizationId(orgId);
        application.setProductPlanId(plan.getId());
        application.setConsentId(consentId);
        application.setPremiumAmount(plan.getPremiumAmount());
        application.setPremiumFrequency(plan.getPremiumFrequency());
        application.setStatus(ApplicationStatus.APPROVED);
        application.setSubmittedAt(now);
        application.setReviewedAt(now);
        application.setCreatedAt(now);
        application.setUpdatedAt(now);
        return applicationRepository.save(application);
    }

    private Policy savePolicy(
            PolicyApplication application, CitizenProfile profile, ProductPlan plan, Instant now) {
        Policy policy = new Policy();
        policy.setId(UUID.randomUUID());
        policy.setPolicyNumber("ING-DEMO-" + UUID.randomUUID());
        policy.setOrganizationId(application.getOrganizationId());
        policy.setApplicationId(application.getId());
        policy.setCitizenProfileId(profile.getId());
        policy.setProductPlanId(plan.getId());
        policy.setDemo(true);
        policy.setStatus(PolicyStatus.ACTIVE);
        policy.setPremiumAmount(plan.getPremiumAmount());
        policy.setPremiumFrequency(plan.getPremiumFrequency());
        policy.setStartDate(LocalDate.now().minusMonths(1));
        policy.setEndDate(LocalDate.now().plusMonths(11));
        policy.setQrVerificationToken(UUID.randomUUID().toString().replace("-", ""));
        policy.setCreatedAt(now);
        policy.setUpdatedAt(now);
        return policyRepository.save(policy);
    }

    private void saveClaim(Policy policy, CitizenProfile profile, UUID orgId, Instant now, ClaimStatus status) {
        Claim claim = new Claim();
        claim.setId(UUID.randomUUID());
        claim.setClaimNumber("CLM-DEMO-" + status.name());
        claim.setPolicyId(policy.getId());
        claim.setOrganizationId(orgId);
        claim.setCitizenProfileId(profile.getId());
        claim.setClaimType("MEDICAL");
        claim.setDescription("Outpatient medical visit after minor accident.");
        claim.setClaimedAmount(BigDecimal.valueOf(75_000));
        claim.setStatus(status);
        claim.setCreatedAt(now.minusSeconds(86_400));
        claim.setUpdatedAt(now);
        claimRepository.save(claim);

        ClaimStatusHistory submitted = new ClaimStatusHistory();
        submitted.setId(UUID.randomUUID());
        submitted.setClaimId(claim.getId());
        submitted.setFromStatus(null);
        submitted.setToStatus(ClaimStatus.SUBMITTED);
        submitted.setReason("Claim submitted");
        submitted.setCreatedAt(now.minusSeconds(86_400));
        claimStatusHistoryRepository.save(submitted);

        if (status == ClaimStatus.SUBMITTED) return;
        ClaimStatusHistory review = new ClaimStatusHistory();
        review.setId(UUID.randomUUID());
        review.setClaimId(claim.getId());
        review.setFromStatus(ClaimStatus.SUBMITTED);
        review.setToStatus(status);
        review.setReason(switch (status) {
            case INFORMATION_REQUIRED -> "Please attach a sample accident report";
            case REJECTED -> "Sample incident predates policy start. You can appeal with corrected dates.";
            case APPROVED -> "Demo approval only. Settlement pending.";
            default -> "Assigned to officer";
        });
        review.setCreatedAt(now.minusSeconds(43_200));
        claimStatusHistoryRepository.save(review);
    }
}
