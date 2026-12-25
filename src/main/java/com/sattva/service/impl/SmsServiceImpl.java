package com.sattva.service.impl;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.sattva.exception.InvalidInputException;
import com.sattva.dto.OTPLessResponse;
import com.sattva.dto.WatiParameter;
import com.sattva.dto.WatiRequestDTO;
import com.sattva.enums.OtpStatus;
import com.sattva.security.JwtHelper;
import com.sattva.service.SmsService;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class SmsServiceImpl implements SmsService {
    private static final Duration TTL = Duration.ofMinutes(5);
    private static final Duration RESEND = Duration.ofSeconds(30);
    private static final int MAX_ATTEMPTS = 5;
    private static final int MAX_ACTIVE = 10_000;

    private record Challenge(String id, int code, Instant issuedAt, int attemptsLeft, boolean delivered) {}

    private final Map<String, Challenge> challenges = new HashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;
    private final RestTemplate http;
    private final JwtHelper jwt;
    private final String url;
    private final String token;
    private final String template;

    @Autowired
    public SmsServiceImpl(RestTemplateBuilder builder, JwtHelper jwt,
                          @Value("${wati.api.url:}") String url,
                          @Value("${wati.api.token:}") String token,
                          @Value("${wati.template.name:}") String template) {
        this(builder.setConnectTimeout(Duration.ofSeconds(4)).setReadTimeout(Duration.ofSeconds(6)).build(),
             jwt, url, token, template, Clock.systemUTC());
    }

    SmsServiceImpl(RestTemplate http, JwtHelper jwt, String url, String token, String template, Clock clock) {
        this.http = http;
        this.jwt = jwt;
        this.url = url;
        this.token = token;
        this.template = template;
        this.clock = clock;
    }

    @Override
    public OTPLessResponse sendOtp(String phoneNumber) {
        if (phoneNumber == null || !phoneNumber.matches("\\+91[6-9][0-9]{9}")) {
            throw new InvalidInputException("Enter a valid Indian mobile number.");
        }
        if (url.isBlank() || token.isBlank() || template.isBlank()) return unavailable();

        Challenge request;
        synchronized (challenges) {
            Instant now = clock.instant();
            challenges.values().removeIf(item -> !now.isBefore(item.issuedAt().plus(TTL)));
            Challenge prior = challenges.get(phoneNumber);
            if (prior != null && now.isBefore(prior.issuedAt().plus(RESEND))) {
                return new OTPLessResponse(OtpStatus.FAILED, "Wait 30 seconds before requesting another code.", null);
            }
            if (prior == null && challenges.size() >= MAX_ACTIVE) return unavailable();
            request = new Challenge(UUID.randomUUID().toString(), 100000 + random.nextInt(900000), now, MAX_ATTEMPTS, false);
            challenges.put(phoneNumber, request);
        }

        boolean sent;
        try {
            var headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(token);
            var uri = UriComponentsBuilder.fromUriString(url)
                    .queryParam("whatsappNumber", phoneNumber.substring(1)).build().toUri();
            var payload = new WatiRequestDTO(template, "onjimart_sign_in",
                    List.of(new WatiParameter("name", String.valueOf(request.code()))));
            var response = http.postForEntity(uri, new HttpEntity<>(payload, headers), com.fasterxml.jackson.databind.JsonNode.class);
            var body = response.getBody();
            sent = response.getStatusCode().is2xxSuccessful()
                    && (body == null || !body.has("result") || body.path("result").asBoolean(false));
        } catch (RestClientException | IllegalArgumentException e) {
            sent = false;
        }
        synchronized (challenges) {
            if (challenges.get(phoneNumber) != request) return unavailable();
            if (!sent) {
                challenges.put(phoneNumber, new Challenge(request.id(), 0, request.issuedAt(), 0, false));
                return unavailable();
            }
            challenges.put(phoneNumber, new Challenge(request.id(), request.code(), request.issuedAt(), MAX_ATTEMPTS, true));
        }
        return new OTPLessResponse(OtpStatus.DELIVERED, "Check WhatsApp for your sign-in code.", request.id());
    }

    @Override
    public boolean verifyOtp(String orderId, int code, String phoneNumber) {
        if (orderId == null || phoneNumber == null) return false;
        synchronized (challenges) {
            Challenge request = challenges.get(phoneNumber);
            if (request == null || !request.delivered() || !request.id().equals(orderId)) return false;
            if (!clock.instant().isBefore(request.issuedAt().plus(TTL)) || request.attemptsLeft() <= 0) return false;
            if (request.code() == code) {
                challenges.put(phoneNumber, new Challenge(request.id(), 0, request.issuedAt(), 0, false));
                return true;
            }
            challenges.put(phoneNumber, new Challenge(request.id(), request.code(), request.issuedAt(),
                    request.attemptsLeft() - 1, true));
            return false;
        }
    }

    private static OTPLessResponse unavailable() {
        return new OTPLessResponse(OtpStatus.FAILED, "Could not send a code. Please try again shortly.", null);
    }

    @Override
    public String generateToken(String phoneNumber, String userId, String type) {
        return jwt.generateToken(phoneNumber, userId, type);
    }
}
