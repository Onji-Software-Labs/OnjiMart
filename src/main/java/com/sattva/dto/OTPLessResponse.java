package com.sattva.dto;

import com.sattva.enums.OtpStatus;

public record OTPLessResponse(OtpStatus status, String message, String orderId) {}
