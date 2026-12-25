package com.sattva.service.impl;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sattva.enums.OtpStatus;
import com.sattva.exception.InvalidInputException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class OtpChallengeTest {
    private static final String PHONE = "+919000000001";
    private static final String URI = "https://wati.example.invalid/send";
    private final TestClock clock = new TestClock();
    private final AtomicInteger deliveredCode = new AtomicInteger();
    private SmsServiceImpl sms;
    private MockRestServiceServer provider;

    @BeforeEach
    void setup() {
        RestTemplate http = new RestTemplate();
        provider = MockRestServiceServer.bindTo(http).build();
        sms = new SmsServiceImpl(http, null, URI, "unit-test-only", "signin", clock);
    }

    @Test
    void givesOnlyOpaqueSessionAndConsumesMatchingChallengeOnce() throws Exception {
        expectProviderSuccess();
        var issued = sms.sendOtp(PHONE);
        assertEquals(OtpStatus.DELIVERED, issued.status());
        assertNotNull(java.util.UUID.fromString(issued.orderId()));
        var json = new ObjectMapper().valueToTree(issued);
        assertEquals(3, json.size());
        assertFalse(json.has("userId"));
        assertFalse(json.has("otp"));
        assertFalse(sms.verifyOtp("other-test-session", deliveredCode.get(), PHONE));
        assertTrue(sms.verifyOtp(issued.orderId(), deliveredCode.get(), PHONE));
        assertFalse(sms.verifyOtp(issued.orderId(), deliveredCode.get(), PHONE));
        assertEquals(OtpStatus.FAILED, sms.sendOtp(PHONE).status());
        provider.verify();
    }

    @Test
    void limitsAttemptsAndRejectsExpiredCodes() {
        expectProviderSuccess();
        var first = sms.sendOtp(PHONE);
        int wrong = deliveredCode.get() == 100000 ? 100001 : 100000;
        for (int i = 0; i < 5; i++) assertFalse(sms.verifyOtp(first.orderId(), wrong, PHONE));
        assertFalse(sms.verifyOtp(first.orderId(), deliveredCode.get(), PHONE));
        provider.verify();
        provider.reset();
        clock.advance(Duration.ofSeconds(31));
        expectProviderSuccess();
        var next = sms.sendOtp(PHONE);
        clock.advance(Duration.ofMinutes(5));
        assertFalse(sms.verifyOtp(next.orderId(), deliveredCode.get(), PHONE));
        provider.verify();
    }

    @Test
    void providerFailureDoesNotIssueAnActiveSession() {
        provider.expect(requestTo(URI + "?whatsappNumber=919000000001"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        var issued = sms.sendOtp(PHONE);
        assertEquals(OtpStatus.FAILED, issued.status());
        assertNull(issued.orderId());
        assertThrows(InvalidInputException.class, () -> sms.sendOtp("bad phone"));
        provider.verify();
    }

    private void expectProviderSuccess() {
        provider.expect(requestTo(URI + "?whatsappNumber=919000000001"))
                .andExpect(req -> {
                    var doc = new ObjectMapper().readTree(((MockClientHttpRequest) req).getBodyAsString());
                    deliveredCode.set(doc.path("parameters").get(0).path("value").asInt());
                })
                .andRespond(withSuccess("{\"result\":true}", MediaType.APPLICATION_JSON));
    }

    private static class TestClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");
        void advance(Duration duration) { now = now.plus(duration); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }
}
