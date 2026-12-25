package com.techyuva.Services;

import java.time.Instant;

/**
 * In-memory session manager for the currently authenticated user.
 * Stores identity, tokens, expiry timestamp, and role — never stores passwords.
 */
public class SessionManager {

    private static final SessionManager INSTANCE = new SessionManager();

    private String currentUser;           // Firebase UID (localId)
    private String email;
    private String displayName;
    private String idToken;
    private String refreshToken;
    private long expiresAtEpochSeconds;
    private String role;

    private SessionManager() {
        // Singleton
    }

    public static SessionManager getInstance() {
        return INSTANCE;
    }

    /**
     * Populates the session directly from a FirebaseAuthService.AuthResponse.
     */
    public synchronized void setSession(FirebaseAuthService.AuthResponse response, String role) {
        if (response == null) {
            throw new IllegalArgumentException("AuthResponse must not be null.");
        }
        setSession(
                response.getLocalId(),
                response.getEmail(),
                response.getDisplayName(),
                response.getIdToken(),
                response.getRefreshToken(),
                response.getExpiresInSeconds(),
                role
        );
    }

    /**
     * Populates the session with core Firebase auth fields.
     */
    public synchronized void setSession(
            String uid,
            String email,
            String idToken,
            String refreshToken,
            long expiresInSeconds,
            String role
    ) {
        setSession(uid, email, null, idToken, refreshToken, expiresInSeconds, role);
    }

    /**
     * Populates the session including an optional display name.
     */
    public synchronized void setSession(
            String uid,
            String email,
            String displayName,
            String idToken,
            String refreshToken,
            long expiresInSeconds,
            String role
    ) {
        this.currentUser = uid;
        this.email = email;
        this.displayName = displayName != null && !displayName.isBlank() ? displayName.trim() : null;
        this.idToken = idToken;
        this.refreshToken = refreshToken;
        long now = Instant.now().getEpochSecond();
        this.expiresAtEpochSeconds = expiresInSeconds > 0 ? now + expiresInSeconds : now;
        this.role = role != null && !role.isBlank() ? role.trim().toUpperCase() : null;
    }

    /**
     * Returns the authenticated user's UID (localId), or null if no session is active.
     */
    public synchronized String getCurrentUser() {
        return currentUser;
    }

    public synchronized String getEmail() {
        return email;
    }

    /**
     * Returns the user's display name if available, otherwise their email.
     */
    public synchronized String getDisplayName() {
        return displayName != null ? displayName : email;
    }

    public synchronized String getIdToken() {
        return idToken;
    }

    public synchronized String getRefreshToken() {
        return refreshToken;
    }

    public synchronized long getExpiresAtEpochSeconds() {
        return expiresAtEpochSeconds;
    }

    public synchronized String getRole() {
        return role;
    }

    /**
     * Returns true only when a UID and ID token are present and the token has not expired.
     */
    public synchronized boolean isAuthenticated() {
        if (currentUser == null || currentUser.isBlank()) {
            return false;
        }
        if (idToken == null || idToken.isBlank()) {
            return false;
        }
        return Instant.now().getEpochSecond() < expiresAtEpochSeconds;
    }

    /**
     * Clears all stored session identity, role, and token values from memory.
     */
    public synchronized void clearSession() {
        this.currentUser = null;
        this.email = null;
        this.displayName = null;
        this.idToken = null;
        this.refreshToken = null;
        this.expiresAtEpochSeconds = 0L;
        this.role = null;
    }
}
