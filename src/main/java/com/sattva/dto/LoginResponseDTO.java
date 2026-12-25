package com.sattva.dto;

import com.sattva.enums.UserType;

public record LoginResponseDTO(String jwtToken, String refreshToken, String phoneNumber,
                               String userId, UserType userType, boolean userOnboardingStatus) {}
