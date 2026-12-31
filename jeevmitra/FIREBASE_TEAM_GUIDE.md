# JeevMitra — Centralized Firebase Team Collaboration Guide

This guide keeps all three developers working safely on the **same Firebase project, authentication system, and Cloud Firestore database** without breaking each other's modules.

---

## 1. Shared Firebase Project Information

| Setting | Value |
| :--- | :--- |
| **Project ID** | `jeevmitra-4f797` |
| **Database ID** | `(default)` (Cloud Firestore REST API v1) |
| **Auth Provider** | Firebase Authentication (Email/Password via REST API) |
| **Media Storage** | Cloudinary (unsigned preset `jeevmitra_upload`, folder `jeevmitra/`) |
| **Central Config** | `src/main/java/com/techyuva/config/FirebaseConfig.java` |
| **Local Config File** | `jeevmitra/firebase.properties` (copy from `firebase.properties.example`) |
| **Master Rules File** | `jeevmitra/firestore.rules` |
| **Backup Rules File** | `jeevmitra/firestore.rules.backup` |

> **Never create a second Firebase project, database, or auth system.** Every developer connects to `jeevmitra-4f797` through `FirebaseConfig`.
> **Never commit** API keys, service account JSON files, or `cloudinary.properties` / local secrets.

---

## 2. Existing Architecture Mapping (`com.techyuva`)

Do **not** create duplicate config/service classes. Reuse the existing centralized classes:

| Layer | Existing Classes (Reuse) |
| :--- | :--- |
| **Config** | `config/FirebaseConfig.java`, `config/CloudinaryConfig.java` |
| **Auth & Session** | `Services/FirebaseAuthService.java`, `Services/SessionManager.java`, `Services/RoleAuthGuard.java` |
| **Media Upload** | `Services/CloudinaryService.java` (pass subfolder e.g. `"rescue_reports"`, `"lost_found"`, `"adoption"`) |
| **Error Handling** | `Services/FirestoreUserService.java` (`ProfileException`, `translateHttpError`) |
| **User / Approval** | `dao/userdao/UserDao.java`, `Services/ApprovalService.java`, `dao/EmergencyContactDao.java` |
| **Rescue Reports** | `model/rescuemodel/RescueReport.java`, `dao/rescuedao/RescueReportDao.java`, `controller/rescuecontroller/RescueReportController.java` |
| **Lost & Found** | `model/LostFoundReport.java`, `dao/LostFoundDao.java`, `controller/LostFoundController.java`, `controller/Admincontroller/LostFoundAdminController.java` |

When implementing the planned modules, follow the exact same pattern (one Model + one DAO + one Controller per module — keep all Firebase HTTP/JSON code out of JavaFX View classes):
- `appointments` → `model/Appointment.java`, `dao/AppointmentDao.java`, `controller/AppointmentController.java`
- `adoption` / `adoption_requests` → `model/AdoptionListing.java`, `model/AdoptionRequest.java`, `dao/AdoptionDao.java`, `controller/AdoptionController.java`
- `feeding_reminders` → `model/FeedingReminder.java`, `dao/FeedingReminderDao.java`, `controller/FeedingReminderController.java`

---

## 3. Collection Structure & Module Ownership

| Collection | Status | Owner | Key Fields | Notes |
| :--- | :--- | :--- | :--- | :--- |
| `users/{uid}` | Active | Shared / Dev 1 | `uid`, `email`, `fullName`, `mobileNumber`, `address`, `role`, `status`, `approvalStatus`, `profileImageUrl`, `emergencyContactName`, `emergencyContactPhone` | Keyed by Firebase Auth UID. Protected role/status fields cannot be edited by owners. |
| `admins/{uid}` | Active | Admin / Governance | `role`, `status` | No client create/update/delete. |
| `app_settings/{docId}` | Active | Admin / Governance | `contactName`, `phoneNumber`, `serviceDescription`, `active` | Signed-in users read; Admin only writes. |
| `doctor_requests/{uid}` | Active | Shared / Dev 1 | `uid`, `fullName`, `email`, `mobileNumber`, `specialization`, `qualification`, `clinicName`, `experience`, `registrationNumber`, `role`, `approvalStatus`, `createdAt` | Pending doctor applications; Admin approves/rejects. |
| `rescue_requests/{uid}` | Active | Shared / Dev 1 | `uid`, `fullName`, `email`, `mobileNumber`, `organizationName`, `role`, `approvalStatus`, `createdAt` | Pending rescue-team applications; Admin approves/rejects. |
| `rescue_reports/{reportId}` | Active | Dev 2 | `reportId`, `userId`, `userName`, `photoPath`, `injuryType`, `description`, `location`, `latitude`, `longitude`, `status`, `assignedTo`, `createdAt`, `updatedAt` | Private per user; Admin & approved Rescue read/manage. Cloudinary folder: `jeevmitra/rescue_reports/`. |
| `lost_found_reports/{reportId}` | Active | Dev 2 / Dev 3 | `reportId`, `userId`, `userName`, `reportType`, `petName`, `animalType`, `breed`, `gender`, `age`, `color`, `identificationMarks`, `location`, `lastSeenDate`, `foundDate`, `contactPhone`, `description`, `photoUrl`, `status`, `isVerified`, `timestamp`, `updatedAt` | Public to signed-in users; owners edit/delete own; Admin verifies/moderates all. Cloudinary folder: `jeevmitra/lost_found/`. |
| `appointments/{appointmentId}` | Planned | Dev 3 | `appointmentId`, `userId`, `userName`, `doctorId`, `doctorName`, `animalDetails`, `date`, `time`, `problem`, `status`, `createdAt`, `updatedAt` | Initial `status = 'PENDING'`. Owner or assigned doctor or Admin reads. |
| `adoption/{listingId}` | Planned | Dev 3 | `listingId`, `petName`, `animalType`, `breed`, `age`, `photoUrl`, `status`, `createdAt` | Signed-in users read; Admin manages listings. |
| `adoption_requests/{requestId}` | Planned | Dev 3 | `requestId`, `listingId`, `userId`, `userName`, `message`, `status`, `createdAt`, `updatedAt` | Private per user; Admin approves/rejects. |
| `feeding_reminders/{reminderId}` | Planned | Dev 3 | `reminderId`, `userId`, `petName`, `title`, `time`, `enabled`, `createdAt` | Strictly private to owner UID. |
| `doctors/{uid}`, `rescues/{uid}` | Legacy | Read-locked | — | Owner/Admin read; Admin write only. |

**Important Firestore REST Rule (All Developers Must Follow):**
- Default `new Gson()` turns `JsonNull` into `{}` which Firestore rejects with `HTTP 400 INVALID_ARGUMENT ("Cannot convert firestore.v1.Value with type unset.")`.
- Always write explicit `"nullValue": "NULL_VALUE"` for nullable fields (see `RescueReportDao.putNullableStr` and `LostFoundDao.putNullableStr`).
- Always use `updateTransforms: [{ "fieldPath": "createdAt", "setToServerValue": "REQUEST_TIME" }]` on `:commit` whenever a security rule checks `== request.time`.
- Never store Base64 images in Firestore — upload to Cloudinary and store the returned `secure_url`.

---

## 4. Security Rules Overview

`jeevmitra/firestore.rules` is organized into independent `match` blocks under `service cloud.firestore`:
- **Users:** Own read/update only (protected fields locked); self-create allowed only with `role == 'user'`.
- **Rescue Reports:** Owners read only their own; regular users cannot change status or delete; Admin can manage all; approved Rescue Team members can accept unassigned `PENDING` cases and advance assigned cases.
- **Lost & Found:** Signed-in users read active/community reports and create with `isVerified == false`; owners update/delete only their own (cannot change `isVerified`, `userId`, `reportId`, `reportType`, `timestamp`); Admin verifies/moderates/deletes any report.
- **Appointments:** Owners create with `PENDING` and read only their own; assigned approved doctors can read/update status on assigned appointments; Admin manages all.
- **Adoption & Requests:** Signed-in users browse `adoption` (Admin writes); users submit/view only their own `adoption_requests` (Admin updates).
- **Feeding Reminders:** Strictly owner-only CRUD.
- **Default Deny:** `match /{document=**} { allow read, write: if false; }`.

---

## 5. Authentication & Trusted Admin Authorization

1. Every Firestore REST request **must** include:
   ```http
   Authorization: Bearer <SessionManager.getInstance().getIdToken()>
   ```
2. **Preferred Admin Check:** Firebase Auth **Custom Claim** `admin: true`, verified in rules via `request.auth.token.get('admin', false) == true`.
   - Assign custom claims **only** from a trusted backend script / Cloud Function using the Firebase Admin SDK (never inside JavaFX code):
     ```js
     // Run in a trusted Node.js admin environment with a service account (NOT in this repo)
     await admin.auth().setCustomUserClaims(ADMIN_UID, { admin: true });
     ```
   - After setting the claim, the Admin must sign out and sign back in to refresh their ID token.
3. **Current Backward-Compatible Fallback:** While migrating to Custom Claims, `isAdmin()` also accepts a manually provisioned `users/{uid}` document with `role == 'admin'` or an active `admins/{uid}` document. Ordinary users **cannot** set or change `role` because `firestore.rules` locks `role` on both create and update.

---

## 6. How to Add a New Collection Safely

1. Agree on the collection name, document ID format, required/optional fields, and owner with all 3 developers.
2. Add the constant `COLLECTION_<NAME>` in the module's Model class.
3. Reuse `FirebaseConfig.getFirestoreCollectionUrl(...)` / `getFirestoreDocumentUrl(...)` and `SessionManager`.
4. Add a **new, standalone `match /<collection>/{docId}` block** in `jeevmitra/firestore.rules` without modifying existing module blocks.
5. Keep `allow read, write: if false;` as the final fallback rule.
6. Test in the Emulator and review the Git diff before asking the project owner to publish.

---

## 7. How to Safely Modify Existing Security Rules

1. Copy current rules first: `Copy-Item firestore.rules firestore.rules.backup`.
2. Edit **only** your module's `match /<collection>/...` section.
3. Never use `allow read, write: if true;`.
4. Never rename/delete existing helper functions (`isSignedIn`, `isOwner`, `isAdmin`, `isApprovedRescue`, `isApprovedDoctor`) without checking every block that calls them.
5. Remember: Firestore's query validator requires direct field checks like `resource.data.userId == request.auth.uid` (not `.get()`) for `where userId == uid` queries.
6. Commit the `.rules` change in Git, run Emulator tests, and wait for project owner approval before publishing in Firebase Console.

---

## 8. Testing Firestore Permissions (Emulator)

`firebase` CLI is not currently installed on this machine (`node` and `npx` are available). To test rules locally with the Firebase Emulator:

```powershell
# 1. Install Firebase CLI (one-time) or use npx
npm install -g firebase-tools

# 2. From jeevmitra/, initialize emulator config only (do NOT overwrite firestore.rules)
firebase init emulators

# 3. Start the Firestore Emulator using the consolidated rules
firebase emulators:start --only firestore
```

Minimum verification matrix before publishing to production:
- Signed-out request to every collection → **DENIED**
- User A reads/writes User B's `users/{uid}`, `rescue_reports`, `appointments`, `adoption_requests`, `feeding_reminders` → **DENIED**
- User A updates own `role` to `admin` or `isVerified` to `true` → **DENIED**
- User A submits `rescue_reports` / `lost_found_reports` / `appointments` / `adoption_requests` with own UID and `PENDING` (`LOST`/`FOUND`) → **ALLOWED**
- User A changes own `rescue_reports.status` or `appointments.status` → **DENIED**
- Admin reads all collections, updates rescue status (`PENDING`/`DISPATCHED`/`RESCUED`), verifies Lost & Found reports, manages `adoption` listings → **ALLOWED**
- Approved Rescue accepts unassigned `PENDING` rescue report and updates own assigned case → **ALLOWED**

---

## 9. Rules to Avoid Breaking Another Developer's Module

1. One DAO/Service + one Model + one Controller per module; zero Firestore calls inside JavaFX View classes.
2. Always call `FirebaseConfig` — never hardcode project URLs or API keys in new files.
3. Never rename existing collection names or field names without searching all `.java` files and `firestore.rules`.
4. Never commit `firebase.properties`, `cloudinary.properties`, or service account keys.
5. Always stop `ScheduledExecutorService` pollers when leaving pages or logging out.
6. Run a full JDK 21 compile before pushing any shared change.
