package com.techyuva.controller.usercontroller;

import com.techyuva.Services.CloudinaryService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.dao.userdao.UserDao;
import com.techyuva.model.UserProfile;
import com.techyuva.view.Login.LoginPage;
import com.techyuva.view.Login.NavigationManager;
import com.techyuva.view.User.Home;

import java.io.File;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * Controller for the User module (profile loading, profile updates with optional
 * Cloudinary avatar upload, password reset, and clean session logout).
 * Always uses the authenticated Firebase UID from SessionManager — never hardcoded IDs.
 */
public class UserController {

    private static final Pattern MOBILE_PATTERN = Pattern.compile("^[0-9]{10,15}$");

    private final UserDao userDao;
    private final FirebaseAuthService authService;

    public UserController() {
        this(new UserDao(), new FirebaseAuthService());
    }

    public UserController(UserDao userDao, FirebaseAuthService authService) {
        this.userDao = userDao != null ? userDao : new UserDao();
        this.authService = authService != null ? authService : new FirebaseAuthService();
    }

    /**
     * Fetches the currently signed-in user's profile from Firestore users/{uid}
     * and refreshes SessionManager + Home.currentUser.
     */
    public CompletableFuture<UserProfile> loadCurrentUserProfile() {
        SessionManager session = SessionManager.getInstance();
        String uid = session.getCurrentUser();
        String idToken = session.getIdToken();

        if (!session.isAuthenticated() || isBlank(uid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Please sign in again to load your profile."));
        }

        return userDao.fetchUserProfile(uid, idToken)
                .thenApply(profile -> {
                    session.updateCurrentProfile(profile);
                    syncHomeDisplayName(profile);
                    return profile;
                });
    }

    /**
     * Validates inputs, optionally uploads a new profile photo to Cloudinary,
     * updates only mutable fields on users/{uid} in Firestore, and refreshes SessionManager.
     */
    public CompletableFuture<UserProfile> updateCurrentUserProfile(
            String fullName,
            String mobileNumber,
            String address,
            File newProfileImage
    ) {
        SessionManager session = SessionManager.getInstance();
        String uid = session.getCurrentUser();
        String idToken = session.getIdToken();

        if (!session.isAuthenticated() || isBlank(uid) || isBlank(idToken)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Your session has expired. Please sign in again."));
        }

        String trimmedName = fullName == null ? "" : fullName.trim();
        String trimmedMobile = mobileNumber == null ? "" : mobileNumber.trim();
        String trimmedAddress = address == null ? "" : address.trim();

        String validationError = validateProfileUpdate(trimmedName, trimmedMobile, newProfileImage);
        if (validationError != null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(validationError));
        }

        CompletableFuture<String> imageUrlStep = newProfileImage != null
                ? userDao.uploadProfileImage(newProfileImage)
                : CompletableFuture.completedFuture(null);

        return imageUrlStep
                .thenCompose(uploadedUrl -> userDao.updateUserProfile(
                        uid, trimmedName, trimmedMobile, trimmedAddress, uploadedUrl, idToken))
                .thenApply(updatedProfile -> {
                    session.updateCurrentProfile(updatedProfile);
                    syncHomeDisplayName(updatedProfile);
                    return updatedProfile;
                });
    }

    /**
     * Sends a Firebase password reset link to the current authenticated user's email.
     */
    public CompletableFuture<Void> sendPasswordResetForCurrentUser() {
        SessionManager session = SessionManager.getInstance();
        String email = session.getEmail();
        if (isBlank(email)) {
            UserProfile profile = session.getCurrentProfile();
            email = profile != null ? profile.getEmail() : null;
        }
        if (isBlank(email)) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("No authenticated email address found for this account."));
        }
        return authService.sendPasswordResetEmail(email.trim());
    }

    /**
     * Clears the active session and returns the window to the Choose Login screen.
     */
    public static void logoutToLogin() {
        Home.stopIncomingCallPoller();
        com.techyuva.Services.FeedingAlarmService.getInstance().cancelAllScheduled();
        SessionManager.getInstance().clearSession();
        Home.currentUser = "";
        Home.homeScene = null;

        if (NavigationManager.getStage() != null && NavigationManager.getScene() != null) {
            LoginPage loginPage = new LoginPage();
            NavigationManager.getStage().setScene(NavigationManager.getScene());
            NavigationManager.resetTo(loginPage.createHomeRoot());
            NavigationManager.getStage().setTitle("JeevMitra - Choose Login");
        } else if (Home.primaryStage != null) {
            LoginPage loginPage = new LoginPage();
            NavigationManager.initialize(
                    Home.primaryStage, loginPage.createHomeRoot(), "JeevMitra - Choose Login");
        }
    }

    public static String validateProfileUpdate(String fullName, String mobileNumber, File newProfileImage) {
        if (isBlank(fullName)) {
            return "Full name cannot be empty.";
        }
        if (!isBlank(mobileNumber)) {
            String digits = mobileNumber.replaceAll("[\\s\\-+()]", "");
            if (!MOBILE_PATTERN.matcher(digits).matches()) {
                return "Please enter a valid mobile number (10 to 15 digits).";
            }
        }
        if (newProfileImage != null) {
            String imageError = CloudinaryService.validateImageFile(newProfileImage);
            if (imageError != null) {
                return imageError;
            }
        }
        return null;
    }

    private static void syncHomeDisplayName(UserProfile profile) {
        if (profile != null && !isBlank(profile.getDisplayName())) {
            Home.currentUser = profile.getDisplayName();
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
