package com.techyuva.dao.userdao;

import com.techyuva.Services.CloudinaryService;
import com.techyuva.Services.FirestoreUserService;
import com.techyuva.model.UserProfile;

import java.io.File;
import java.util.concurrent.CompletableFuture;

/**
 * Data Access Object for User profile persistence in Cloud Firestore (users/{uid})
 * and profile image uploads via Cloudinary unsigned upload preset.
 */
public class UserDao {

    private static final String PROFILE_IMAGES_FOLDER = "profile_images";

    private final FirestoreUserService firestoreUserService;
    private final CloudinaryService cloudinaryService;

    public UserDao() {
        this(new FirestoreUserService(), new CloudinaryService());
    }

    public UserDao(FirestoreUserService firestoreUserService, CloudinaryService cloudinaryService) {
        this.firestoreUserService = firestoreUserService != null
                ? firestoreUserService
                : new FirestoreUserService();
        this.cloudinaryService = cloudinaryService != null
                ? cloudinaryService
                : new CloudinaryService();
    }

    public CompletableFuture<UserProfile> fetchUserProfile(String uid, String idToken) {
        return firestoreUserService.fetchUserProfile(uid, idToken);
    }

    public CompletableFuture<UserProfile> updateUserProfile(
            String uid,
            String fullName,
            String mobileNumber,
            String address,
            String profileImageUrl,
            String idToken
    ) {
        return firestoreUserService.updateUserProfile(
                uid, fullName, mobileNumber, address, profileImageUrl, idToken);
    }

    public CompletableFuture<String> uploadProfileImage(File imageFile) {
        return cloudinaryService.uploadImage(imageFile, PROFILE_IMAGES_FOLDER);
    }
}
