package com.sattva.util;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.sattva.model.User;
import com.sattva.exception.UnauthorizedException;
import com.sattva.exception.ForbiddenException;

public class SecurityUtil {

    public static String requireUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof User user) {
            return user.getId();
        }
        throw new UnauthorizedException("Sign in to continue.");
    }

    public static void requireOwner(String ownerId) {
        if (!requireUserId().equals(ownerId)) throw new ForbiddenException("This account belongs to another user.");
    }

    // Method to get the current user ID from Spring Security Context
    public static String getCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated()) {
            Object principal = auth.getPrincipal();
            if (principal instanceof User) {
                return ((User) principal).getId();
            }
        }
        return "1"; // Default ID for system-initiated actions
    }
}