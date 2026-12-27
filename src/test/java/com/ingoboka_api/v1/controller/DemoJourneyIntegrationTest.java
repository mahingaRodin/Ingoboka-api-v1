package com.ingoboka_api.v1.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.ingoboka_api.v1.identity.seeders.DemoDataSeeder;
import com.ingoboka_api.v1.support.IntegrationTestSupport;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Transactional
@EnabledIf("com.ingoboka_api.v1.support.IntegrationTestSupport#isEnabled")
class DemoJourneyIntegrationTest extends IntegrationTestSupport {
    @Autowired DemoDataSeeder seeder;
    @Autowired JdbcTemplate db;
    String password;
    String citizen;
    String plan;
    static final String API = "/api/v1/";
    static final String ACCEPT = "\"acceptance\":{\"productTerms\":true,\"sharing\":true,\"demoAcknowledged\":true,\"language\":\"rw\"}";

    @BeforeEach void seed() throws Exception {
        password = UUID.randomUUID() + "Aa1!";
        ReflectionTestUtils.setField(seeder, "seedEnabled", true);
        ReflectionTestUtils.setField(seeder, "demoPassword", password);
        try {
            seeder.run(null);
            seeder.run(null);
        } finally {
            ReflectionTestUtils.setField(seeder, "seedEnabled", false);
        }
        citizen = loginAccessToken("+250780000001", password);
        plan = db.queryForObject("SELECT id::text FROM product_plans WHERE code='PA-MONTHLY'", String.class);
    }

    JsonNode data(ResultActions action) throws Exception {
        var response = action.andReturn().getResponse();
        var root = objectMapper.readTree(response.getContentAsString());
        assertTrue(response.getStatus()/100 == 2, () -> response.getStatus() + " " + root.path("message"));
        return root.path("data");
    }

    JsonNode start() throws Exception {
        var app = data(post(API+"applications", "{\"productPlanId\":\""+plan+"\","+ACCEPT+"}", citizen));
        assertEquals("APPROVED", app.path("status").asText());
        return data(post(API+"payments/initiate", "{\"applicationId\":\""+app.path("id").asText()+"\"}", citizen));
    }

    JsonNode callback(JsonNode payment, String state) throws Exception {
        return data(post(API+"payments/sandbox/callback", objectMapper.writeValueAsString(Map.of(
                "providerReference",payment.path("providerReference").asText(),"status",state)), citizen));
    }

    @Test void enrollmentDelayedConfirmationAndQr() throws Exception {
        var payment = start();
        assertEquals("PENDING",callback(payment,"PENDING").path("status").asText());
        assertEquals("SUCCESS",callback(payment,"SUCCESS").path("status").asText());
        assertEquals("SUCCESS",callback(payment,"SUCCESS").path("status").asText());
        assertEquals("SUCCESS",callback(payment,"FAILED").path("status").asText());
        var card = data(get(API+"policies/"+payment.path("policyId").asText()+"/card",citizen));
        assertEquals("ACTIVE",card.path("status").asText());
        var qr = data(get(API+"verify/"+card.path("qrToken").asText()));
        assertTrue(qr.path("demo").asBoolean());
        assertFalse(qr.path("valid").asBoolean(true));
        for (String key : new String[]{"id","holderName","citizenProfileId","phone","nationalId","members"})
            assertFalse(qr.has(key));
        assertEquals(1,db.queryForObject("SELECT count(*) FROM payment_events WHERE payment_id=? AND event_type='WEBHOOK_SUCCESS'",
                Integer.class, UUID.fromString(payment.path("id").asText())));
    }

    @Test void failedPaymentStaysInactive() throws Exception {
        var payment = start();
        assertEquals("FAILED",callback(payment,"FAILED").path("status").asText());
        assertEquals("FAILED",callback(payment,"SUCCESS").path("status").asText());
        assertEquals("PENDING_PAYMENT",db.queryForObject("SELECT status FROM policies WHERE id=?", String.class,
                UUID.fromString(payment.path("policyId").asText())));
    }

    @Test void consentRequired() throws Exception {
        post(API+"applications","{\"productPlanId\":\""+plan+"\"}",citizen).andExpect(status().is4xxClientError());
    }

    @Test void assistedApplication() throws Exception {
        String agent = loginAccessToken("agent@demo.invalid",password);
        var result = data(post(API+"agent/applications","{\"citizenPhone\":\"+250780000001\",\"productPlanId\":\""+plan+"\","+ACCEPT+"}",agent));
        assertEquals("APPROVED",result.path("status").asText());
        assertEquals(1,data(get(API+"agent/applications",agent)).path("content").size());
    }

    @Test void complaints() throws Exception {
        String admin = loginPlatformAdmin();
        String id = data(post(API+"complaints","{\"category\":\"PAYMENT\",\"description\":\"Sample delayed payment\"}",citizen)).asText();
        String url = API+"complaints/"+id+"/updates";
        for (String state : new String[]{"IN_REVIEW","RESOLVED","CLOSED","ESCALATED"}) {
            data(post(url,"{\"status\":\""+state+"\",\"message\":\"Sample response\"}", state.equals("ESCALATED") ? citizen : admin));
        }
        var ticket = data(get(API+"complaints",citizen)).get(0);
        assertEquals(4,ticket.path("history").size());
        assertEquals("ESCALATED",ticket.path("status").asText());
        get(API+"complaints",loginAccessToken("agent@demo.invalid",password)).andExpect(status().isForbidden());
    }

    void sample(String url) throws Exception {
        var file = new MockMultipartFile("files","sample.txt","text/plain",
                "DEMO: synthetic accident report. No personal information.".getBytes());
        data(mockMvc.perform(multipart(url+"/documents").file(file).header("Authorization","Bearer "+citizen)));
    }

    @Test void claimsReviewAndAppeal() throws Exception {
        String officer = loginAccessToken("claims@demo.invalid", password);
        String policy = db.queryForObject("SELECT id::text FROM policies WHERE demo AND status='ACTIVE' LIMIT 1",String.class);
        String url = API+"claims/"+data(post(API+"claims","{\"policyId\":\""+policy+"\",\"claimType\":\"ACCIDENT\",\"description\":\"Synthetic accident\",\"claimedAmount\":1000}",citizen)).path("id").asText();
        sample(url);
        data(post(url+"/submit","{}",citizen));
        data(patch(url+"/status","{\"status\":\"INFORMATION_REQUIRED\",\"reason\":\"Supply sample report\"}",officer));
        sample(url);
        data(post(url+"/decision","{\"decision\":\"REJECTED\",\"reason\":\"Sample event outside policy period\"}",officer));
        assertEquals("REJECTED",data(get(url,citizen)).path("status").asText());
        data(post(url+"/appeals","{\"reason\":\"Please review revised sample dates\"}",citizen));
    }
    @Test void mismatchedPaymentRejected() throws Exception {
        var payment = start();
        String callback = objectMapper.writeValueAsString(Map.of("providerReference",payment.path("providerReference").asText(),
                "status","SUCCESS","amount",1,"currency","USD"));
        post(API+"payments/sandbox/callback",callback).andExpect(status().isUnauthorized());
        post(API+"payments/sandbox/callback",callback,citizen).andExpect(status().is4xxClientError());
        assertEquals("PENDING",data(get(API+"payments/"+payment.path("id").asText()+"/status",citizen)).path("status").asText());
    }

    @Test void platformCannotDecideForAnInsurer() throws Exception {
        String claim = db.queryForObject("SELECT id::text FROM claims WHERE claim_number='CLM-DEMO-SUBMITTED'",String.class);
        post(API+"claims/"+claim+"/decision","{\"decision\":\"APPROVED\",\"reason\":\"Demo decision\"}",loginPlatformAdmin())
                .andExpect(status().is4xxClientError());
    }

    @Test void citizenCannotAccessAnotherWallet() throws Exception {
        var payment = start();
        String phone = "+25079" + randomPhoneSuffix();
        String email = "demo."+randomPhoneSuffix()+"@test.invalid";
        post(API+"auth/register",objectMapper.writeValueAsString(Map.of("fullName","Demo Second","phone",phone,
                "nationalId","119977665544"+randomPhoneSuffix().substring(0,4),"email",email,"password",password,
                "province","City of Kigali","district","Nyarugenge","sector","Gitega","cell","Akabahizi","village","Gihanga")))
                .andExpect(status().isCreated());
        String otp = com.ingoboka_api.v1.support.OtpTestSupport.latestOtpFor(otpService,"SIGNUP",phone);
        String other = data(post(API+"auth/verify-otp",objectMapper.writeValueAsString(Map.of("phoneNumber",phone,"otp",otp))))
                .path("accessToken").asText();
        get(API+"policies/"+payment.path("policyId").asText()+"/card",other).andExpect(status().is4xxClientError());
        get(API+"payments/"+payment.path("id").asText()+"/status",other).andExpect(status().is4xxClientError());
        post(API+"payments/sandbox/callback",objectMapper.writeValueAsString(Map.of("status","SUCCESS",
                "providerReference",payment.path("providerReference").asText())),other).andExpect(status().is4xxClientError());
    }

    @Autowired com.ingoboka_api.v1.identity.services.OtpService otpService;
}
