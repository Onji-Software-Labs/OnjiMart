package com.sattva.service;

import com.sattva.dto.OTPLessResponse;

public interface SmsService {
    OTPLessResponse sendOtp(String phoneNumber);
    boolean verifyOtp(String orderId, int code, String phoneNumber);
    String generateToken(String phoneNumber, String userId, String type);
}
