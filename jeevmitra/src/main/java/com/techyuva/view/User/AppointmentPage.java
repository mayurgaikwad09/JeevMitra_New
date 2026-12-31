package com.techyuva.view.User;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.controller.AppointmentController;
import com.techyuva.model.Appointment;
import com.techyuva.model.UserProfile;
import com.techyuva.model.rescuemodel.DoctorCoordinationRequest.DoctorDirectoryEntry;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.awt.Desktop;
import java.net.URI;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AppointmentPage {

    private static final String GREEN = "#087653";
    private static final String DARK_GREEN = "#064C38";
    private static final String BACKGROUND = "#F2FAF6";
    private static final String BORDER = "#DCECE5";
    private static final String TEXT = "#153F36";

    private final AppointmentController controller = new AppointmentController();
    private final ObservableList<DoctorDirectoryEntry> approvedDoctors = FXCollections.observableArrayList();
    private final ObservableList<Appointment> myAppointments = FXCollections.observableArrayList();
    private final Map<String, String> lastSeenStatuses = new HashMap<>();
    private final Map<String, String> lastSeenCallStatuses = new HashMap<>();

    private VBox myListBox;
    private VBox incomingCallBannerHost;
    private Label myStatusBanner;
    private Label notificationBanner;
    private ComboBox<String> myStatusFilter;
    private Label doctorLoadHint;

    public Scene getAppointmentScene(Runnable backToHome) {
        return getAppointmentScene(backToHome, null, null, null, null, null, null, null);
    }

    /**
     * Opens the existing Appointment Booking workflow prefilled with pet details
     * and AI Health Scan summary/symptoms.
     */
    public Scene getAppointmentScene(
            Runnable backToHome,
            String prefillPetName,
            String prefillAnimalType,
            String prefillBreed,
            String prefillAge,
            String prefillAgeUnit,
            String prefillReason,
            String prefillNotes
    ) {
        SessionManager session = SessionManager.getInstance();
        UserProfile profile = session.getCurrentProfile();

        // Owner Details
        TextField ownerName = input("Enter full name");
        if (profile != null && profile.getDisplayName() != null) ownerName.setText(profile.getDisplayName());
        TextField contactNumber = input("Enter contact number");
        if (profile != null && profile.getMobileNumber() != null) contactNumber.setText(profile.getMobileNumber());
        GridPane ownerGrid = grid();
        ownerGrid.add(field("Full Name *", ownerName), 0, 0, 3, 1);
        ownerGrid.add(field("Contact Number *", contactNumber), 0, 1, 3, 1);
        VBox ownerCard = section(1, "Owner Details", "Your contact information", ownerGrid);

        // Pet Details
        TextField petName = input("Enter your pet name");
        if (prefillPetName != null && !prefillPetName.isBlank()) petName.setText(prefillPetName.trim());
        ComboBox<String> animalType = combo("Select Animal Type", "Dog", "Cat", "Bird", "Rabbit", "Other");
        if (prefillAnimalType != null && animalType.getItems().contains(prefillAnimalType.trim())) {
            animalType.setValue(prefillAnimalType.trim());
        }
        TextField breed = input("Enter breed (optional)");
        if (prefillBreed != null && !prefillBreed.isBlank()) breed.setText(prefillBreed.trim());
        TextField age = input("Enter age");
        if (prefillAge != null && !prefillAge.isBlank()) age.setText(prefillAge.trim());
        ComboBox<String> ageUnit = combo("Years", "Months", "Years");
        if (prefillAgeUnit != null && ageUnit.getItems().contains(prefillAgeUnit.trim())) {
            ageUnit.setValue(prefillAgeUnit.trim());
        }
        GridPane petGrid = grid();
        petGrid.add(field("Pet Name *", petName), 0, 0);
        petGrid.add(field("Animal Type *", animalType), 1, 0);
        petGrid.add(field("Breed", breed), 0, 1);
        HBox ageBox = new HBox(8, age, ageUnit);
        HBox.setHgrow(age, Priority.ALWAYS);
        ageUnit.setPrefWidth(115);
        petGrid.add(field("Age *", ageBox), 1, 1);
        VBox petCard = section(2, "Pet Details", "Information about your pet", petGrid);

        // Appointment Details — REAL approved veterinarians from Firestore
        ComboBox<String> reason = combo("Select Reason", "General Checkup",
                "Vaccination", "Illness / Injury", "Dental Care", "Grooming", "Follow-up", "Other");
        if (prefillReason != null && !prefillReason.isBlank() && reason.getItems().contains(prefillReason.trim())) {
            reason.setValue(prefillReason.trim());
        }
        ComboBox<DoctorDirectoryEntry> veterinarian = new ComboBox<>(approvedDoctors);
        veterinarian.setPromptText("Select approved veterinarian");
        veterinarian.setMaxWidth(Double.MAX_VALUE);
        veterinarian.setPrefHeight(42);
        veterinarian.setStyle(inputStyle());

        doctorLoadHint = new Label("Loading approved veterinarians from Firebase...");
        doctorLoadHint.setWrapText(true);
        doctorLoadHint.setStyle("-fx-font-size:11.5px;-fx-text-fill:#648078;");
        veterinarian.setOnAction(e -> {
            DoctorDirectoryEntry d = veterinarian.getValue();
            if (d != null) {
                doctorLoadHint.setText("Selected: " + d.fullName()
                        + (d.specialization() != null && !d.specialization().isBlank() ? " • " + d.specialization() : "")
                        + (d.clinicName() != null && !d.clinicName().isBlank() ? " • " + d.clinicName() : ""));
            }
        });

        ComboBox<String> consultation = combo("Select Type",
                "In-Person Consultation", "Video Consultation");

        GridPane appointmentGrid = grid();
        appointmentGrid.add(field("Reason for Visit *", reason), 0, 0);
        appointmentGrid.add(field("Veterinarian *", new VBox(4, veterinarian, doctorLoadHint)), 1, 0);
        appointmentGrid.add(field("Consultation Type *", consultation), 2, 0);
        VBox appointmentCard = section(3, "Appointment Details",
                "Reason for visit, approved doctor & consultation mode", appointmentGrid);

        // Date and time
        DatePicker datePicker = new DatePicker(LocalDate.now().plusDays(1));
        datePicker.setMaxWidth(Double.MAX_VALUE);
        datePicker.setPrefHeight(42);
        ComboBox<String> timeSlot = combo("Select time slot",
                "09:00 AM - 10:00 AM", "10:00 AM - 11:00 AM",
                "11:00 AM - 12:00 PM", "12:00 PM - 01:00 PM",
                "02:00 PM - 03:00 PM", "03:00 PM - 04:00 PM",
                "04:00 PM - 05:00 PM");
        GridPane dateGrid = grid();
        dateGrid.add(field("Appointment Date *", datePicker), 0, 0);
        dateGrid.add(field("Time Slot *", timeSlot), 1, 0);
        VBox dateCard = section(4, "Date & Time", "Choose your preferred date and time", dateGrid);

        // Notes
        TextArea notes = new TextArea();
        notes.setPromptText("Describe your pet's symptoms, behaviour or any specific concerns...");
        if (prefillNotes != null && !prefillNotes.isBlank()) notes.setText(prefillNotes.trim());
        notes.setWrapText(true);
        notes.setPrefRowCount(2);
        notes.setStyle(inputStyle() + "-fx-padding:10px;");
        VBox notesContent = new VBox(8, label("Symptoms / Problem Description"), notes);
        VBox notesCard = section(5, "Additional Information",
                "Describe your pet's problem or specific concerns", notesContent);

        Button clearButton = new Button("⟳   Clear Form");
        clearButton.setMaxWidth(Double.MAX_VALUE);
        clearButton.setPrefHeight(44);
        clearButton.setStyle("-fx-background-color:#EAF7F0;-fx-text-fill:" + DARK_GREEN
                + ";-fx-border-color:" + GREEN + ";-fx-border-radius:9px;"
                + "-fx-background-radius:9px;-fx-font-size:14px;-fx-font-weight:bold;-fx-cursor:hand;");

        Button bookButton = new Button("▣   Submit Appointment");
        bookButton.setMaxWidth(Double.MAX_VALUE);
        bookButton.setPrefHeight(44);
        bookButton.setStyle("-fx-background-color:" + GREEN + ";-fx-text-fill:white;"
                + "-fx-background-radius:9px;-fx-font-size:14px;-fx-font-weight:bold;-fx-cursor:hand;");

        HBox actions = new HBox(12, clearButton, bookButton);
        HBox.setHgrow(clearButton, Priority.ALWAYS);
        HBox.setHgrow(bookButton, Priority.ALWAYS);
        notesContent.getChildren().add(actions);

        clearButton.setOnAction(e -> {
            petName.clear();
            animalType.getSelectionModel().clearSelection();
            breed.clear();
            age.clear();
            ageUnit.getSelectionModel().select("Years");
            reason.getSelectionModel().clearSelection();
            veterinarian.getSelectionModel().clearSelection();
            consultation.getSelectionModel().clearSelection();
            datePicker.setValue(LocalDate.now().plusDays(1));
            timeSlot.getSelectionModel().clearSelection();
            notes.clear();
        });

        // Header
        Text title = new Text("Appointments & Video Consultation");
        title.setFont(Font.font("System", FontWeight.BOLD, 26));
        title.setFill(Color.web("#073E38"));
        Label subtitle = new Label("Book with an approved veterinarian and track confirmations, reschedules & video calls.");
        subtitle.setStyle("-fx-font-size:13px;-fx-text-fill:#648078;");
        HBox header = new HBox(new VBox(3, title, subtitle));
        header.setAlignment(Pos.CENTER_LEFT);

        HBox ownerPetRow = new HBox(14, ownerCard, petCard);
        HBox.setHgrow(ownerCard, Priority.ALWAYS);
        HBox.setHgrow(petCard, Priority.ALWAYS);

        HBox appointmentDateRow = new HBox(14, appointmentCard, dateCard);
        HBox.setHgrow(appointmentCard, Priority.ALWAYS);
        HBox.setHgrow(dateCard, Priority.ALWAYS);

        VBox bookingForm = new VBox(14, ownerPetRow, appointmentDateRow, notesCard);
        bookingForm.setPadding(new Insets(16, 6, 16, 6));
        ScrollPane bookingScroll = new ScrollPane(bookingForm);
        bookingScroll.setFitToWidth(true);
        bookingScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        bookingScroll.setStyle("-fx-background:" + BACKGROUND + ";-fx-background-color:" + BACKGROUND + ";-fx-border-color:transparent;");
        Sidebar.makeVerticalScrollBarSlim(bookingScroll);

        // Stylish highlighted toggle buttons for Book Appointment & My Appointments
        Button tabBookBtn = new Button("▣  Book Appointment");
        Button tabMyBtn = new Button("📋  My Appointments");
        tabBookBtn.setPrefHeight(42);
        tabMyBtn.setPrefHeight(42);
        tabBookBtn.setMinWidth(185);
        tabMyBtn.setMinWidth(185);

        javafx.scene.Node myAppointmentsPane = buildMyAppointmentsTab();
        StackPane tabContent = new StackPane(bookingScroll, myAppointmentsPane);
        VBox.setVgrow(tabContent, Priority.ALWAYS);

        final boolean[] bookSelected = {true};
        Runnable applyTabState = () -> {
            bookingScroll.setVisible(bookSelected[0]);
            bookingScroll.setManaged(bookSelected[0]);
            myAppointmentsPane.setVisible(!bookSelected[0]);
            myAppointmentsPane.setManaged(!bookSelected[0]);
            styleAppointmentTabBtn(tabBookBtn, bookSelected[0], false);
            styleAppointmentTabBtn(tabMyBtn, !bookSelected[0], false);
        };
        tabBookBtn.setOnAction(e -> {
            bookSelected[0] = true;
            applyTabState.run();
        });
        tabMyBtn.setOnAction(e -> {
            bookSelected[0] = false;
            applyTabState.run();
            refreshMyAppointments();
        });
        tabBookBtn.setOnMouseEntered(e -> styleAppointmentTabBtn(tabBookBtn, bookSelected[0], true));
        tabBookBtn.setOnMouseExited(e -> styleAppointmentTabBtn(tabBookBtn, bookSelected[0], false));
        tabMyBtn.setOnMouseEntered(e -> styleAppointmentTabBtn(tabMyBtn, !bookSelected[0], true));
        tabMyBtn.setOnMouseExited(e -> styleAppointmentTabBtn(tabMyBtn, !bookSelected[0], false));
        applyTabState.run();

        HBox tabBar = new HBox(10, tabBookBtn, tabMyBtn);
        tabBar.setAlignment(Pos.CENTER_LEFT);
        tabBar.setPadding(new Insets(6));
        tabBar.setStyle("-fx-background-color:white;-fx-border-color:" + BORDER
                + ";-fx-border-radius:12;-fx-background-radius:12;");
        tabBar.setEffect(new DropShadow(8, 0, 2, Color.rgb(6, 78, 59, 0.05)));

        bookButton.setOnAction(e -> {
            if (!session.isAuthenticated()) {
                alert(Alert.AlertType.WARNING, "Sign In Required", "Please sign in before booking an appointment.");
                return;
            }
            DoctorDirectoryEntry doc = veterinarian.getValue();
            if (ownerName.getText().trim().isEmpty()
                    || contactNumber.getText().trim().isEmpty()
                    || petName.getText().trim().isEmpty()
                    || animalType.getValue() == null
                    || age.getText().trim().isEmpty()
                    || reason.getValue() == null
                    || doc == null
                    || consultation.getValue() == null
                    || datePicker.getValue() == null
                    || timeSlot.getValue() == null) {
                alert(Alert.AlertType.WARNING, "Missing Information",
                        "Please select an approved veterinarian and complete all required fields marked with *.");
                return;
            }
            if (datePicker.getValue().isBefore(LocalDate.now())) {
                alert(Alert.AlertType.WARNING, "Invalid Date", "Please select today or a future date.");
                return;
            }
            String cleanContact = contactNumber.getText().trim().replaceAll("[\\s()+-]", "");
            if (!cleanContact.matches("[0-9]{10,13}")) {
                alert(Alert.AlertType.WARNING, "Invalid Contact Number", "Please enter a valid 10–13 digit phone number.");
                return;
            }

            bookButton.setDisable(true);
            bookButton.setText("Checking slot & saving...");
            controller.bookAppointment(
                    ownerName.getText().trim(),
                    contactNumber.getText().trim(),
                    doc.uid(),
                    doc.fullName(),
                    petName.getText().trim(),
                    animalType.getValue(),
                    breed.getText().trim(),
                    age.getText().trim() + " " + ageUnit.getValue(),
                    reason.getValue(),
                    consultation.getValue(),
                    datePicker.getValue().toString(),
                    timeSlot.getValue(),
                    notes.getText().trim()
            ).whenComplete((saved, err) -> Platform.runLater(() -> {
                bookButton.setDisable(false);
                bookButton.setText("▣   Submit Appointment");
                if (err != null) {
                    alert(Alert.AlertType.ERROR, "Booking Failed", FirebaseAuthService.extractUserMessage(err));
                    return;
                }
                alert(Alert.AlertType.INFORMATION, "Appointment Submitted",
                        "Your appointment request has been sent to " + saved.getDoctorName() + "!\n\n"
                        + "Appointment ID: " + saved.getAppointmentId() + "\n"
                        + "Mode: " + saved.getConsultationTypeDisplay() + "\n"
                        + "Date & Time: " + saved.getDate() + " | " + saved.getTime() + "\n"
                        + "Status: " + saved.getStatus());
                clearButton.fire();
                bookSelected[0] = false;
                applyTabState.run();
                refreshMyAppointments();
            }));
        });

        VBox mainCol = new VBox(12, header, tabBar, tabContent);
        mainCol.setPadding(new Insets(18));
        mainCol.setStyle("-fx-background-color:" + BACKGROUND + ";");

        VBox sidebar = Sidebar.create("Book Appointment");

        HBox root = new HBox(0, sidebar, mainCol);
        HBox.setHgrow(mainCol, Priority.ALWAYS);
        root.setStyle("-fx-background-color:" + BACKGROUND + ";");

        Scene scene = com.techyuva.view.Login.NavigationManager.createSizedScene(root);
        root.sceneProperty().addListener((obs, oldS, newS) -> {
            if (oldS != null && newS == null) controller.stopAutoRefresh();
        });

        loadApprovedDoctors();
        refreshMyAppointments();
        return scene;
    }

    private VBox buildMyAppointmentsTab() {
        myStatusFilter = new ComboBox<>();
        myStatusFilter.getItems().addAll("All", "PENDING", "CONFIRMED", "ACCEPTED", "RESCHEDULE_REQUESTED", "COMPLETED", "REJECTED", "CANCELLED");
        myStatusFilter.setValue("All");
        myStatusFilter.setOnAction(e -> renderMyAppointments());

        Button refreshBtn = new Button("↻ Refresh");
        refreshBtn.setStyle("-fx-background-color:" + GREEN + ";-fx-text-fill:white;-fx-font-weight:bold;"
                + "-fx-background-radius:8;-fx-padding:7 14;-fx-cursor:hand;");
        refreshBtn.setOnAction(e -> {
            com.techyuva.Services.FirestoreRequestGuard.getInstance()
                    .invalidateScope(Appointment.COLLECTION_APPOINTMENTS);
            refreshMyAppointments();
        });

        myStatusBanner = new Label("Loading your appointments...");
        myStatusBanner.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#648078;");

        notificationBanner = new Label("");
        notificationBanner.setWrapText(true);
        notificationBanner.setMaxWidth(Double.MAX_VALUE);
        notificationBanner.setVisible(false);
        notificationBanner.setManaged(false);
        notificationBanner.setStyle("-fx-background-color:#DCFCE7;-fx-text-fill:#166534;-fx-font-weight:bold;"
                + "-fx-padding:9 12;-fx-background-radius:8;");

        HBox top = new HBox(12, myStatusFilter, refreshBtn, myStatusBanner);
        top.setAlignment(Pos.CENTER_LEFT);

        myListBox = new VBox(12);
        incomingCallBannerHost = new VBox(8);
        ScrollPane sp = new ScrollPane(myListBox);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.setStyle("-fx-background:" + BACKGROUND + ";-fx-background-color:" + BACKGROUND + ";");

        VBox wrapper = new VBox(12, top, notificationBanner, incomingCallBannerHost, sp);
        wrapper.setPadding(new Insets(14, 4, 14, 4));
        VBox.setVgrow(sp, Priority.ALWAYS);
        return wrapper;
    }

    private void loadApprovedDoctors() {
        controller.loadApprovedDoctors().whenComplete((list, err) -> Platform.runLater(() -> {
            if (err != null) {
                doctorLoadHint.setText("Could not load doctors: " + FirebaseAuthService.extractUserMessage(err));
                return;
            }
            approvedDoctors.setAll(list);
            doctorLoadHint.setText(list.isEmpty()
                    ? "No approved veterinarians found in Firebase yet."
                    : list.size() + " approved veterinarian(s) available.");
        }));
    }

    private void refreshMyAppointments() {
        if (!SessionManager.getInstance().isAuthenticated()) return;
        controller.loadMyAppointments().whenComplete((list, err) -> Platform.runLater(() -> {
            if (err != null) {
                myStatusBanner.setText("Sync note: " + FirebaseAuthService.extractUserMessage(err));
                return;
            }
            // In-app status-change & video-call notification
            for (Appointment a : list) {
                String prev = lastSeenStatuses.get(a.getAppointmentId());
                if (prev != null && !prev.equals(a.getStatus())) {
                    notificationBanner.setText("🔔 Appointment " + a.getAppointmentId()
                            + " updated: " + prev + " → " + a.getStatus());
                    notificationBanner.setVisible(true);
                    notificationBanner.setManaged(true);
                }
                lastSeenStatuses.put(a.getAppointmentId(), a.getStatus());

                String prevCall = lastSeenCallStatuses.get(a.getAppointmentId());
                String curCall = a.getConsultationStatus() + "|" + a.getCallInitiatedBy();
                if (prevCall != null && !prevCall.equals(curCall)) {
                    if (a.isIncomingCallForUser()) {
                        notificationBanner.setText("📞 Dr. " + a.getDoctorName()
                                + " is calling you for " + a.getPetName() + " (" + a.getAppointmentId() + ")!");
                        notificationBanner.setVisible(true);
                        notificationBanner.setManaged(true);
                    } else if (Appointment.CONSULT_ACTIVE.equals(a.getConsultationStatus())) {
                        notificationBanner.setText("📹 Video call is ACTIVE for " + a.getPetName()
                                + " — click 'Join Active Video Call' to connect.");
                        notificationBanner.setVisible(true);
                        notificationBanner.setManaged(true);
                    }
                }
                lastSeenCallStatuses.put(a.getAppointmentId(), curCall);
            }
            myAppointments.setAll(list);
            myStatusBanner.setText("Synced • " + list.size() + " appointment(s) (click Refresh for latest updates)");
            renderIncomingCallBanners();
            renderMyAppointments();
            if (Home.instance != null) {
                Home.instance.applyLoadedAppointments(list);
            }
        }));
    }

    private void renderIncomingCallBanners() {
        if (incomingCallBannerHost == null) return;
        incomingCallBannerHost.getChildren().clear();
        for (Appointment inc : AppointmentController.filterIncomingCallsForUser(myAppointments)) {
            Label hdr = new Label("📞 Incoming Video Call from Dr. " + inc.getDoctorName());
            hdr.setStyle("-fx-font-size:14.5px;-fx-font-weight:bold;-fx-text-fill:#92400E;");
            Label meta = new Label("Pet: " + inc.getPetName() + " (" + inc.getAnimalType() + ")"
                    + "  •  Appointment ID: " + inc.getAppointmentId());
            meta.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#78350F;");
            Button acceptBtn = new Button("✓ Accept & Join Call");
            acceptBtn.setStyle("-fx-background-color:#15803D;-fx-text-fill:white;-fx-font-weight:bold;"
                    + "-fx-background-radius:7;-fx-padding:7 12;-fx-cursor:hand;");
            acceptBtn.setOnAction(e -> {
                acceptBtn.setDisable(true);
                controller.acceptVideoCallByUser(inc).whenComplete((roomUrl, err) -> Platform.runLater(() -> {
                    acceptBtn.setDisable(false);
                    if (err != null) {
                        alert(Alert.AlertType.ERROR, "Accept Call Failed", FirebaseAuthService.extractUserMessage(err));
                        return;
                    }
                    openUrl(roomUrl);
                    refreshMyAppointments();
                }));
            });
            Button declineBtn = new Button("✕ Decline");
            declineBtn.setStyle("-fx-background-color:#B91C1C;-fx-text-fill:white;-fx-font-weight:bold;"
                    + "-fx-background-radius:7;-fx-padding:7 12;-fx-cursor:hand;");
            declineBtn.setOnAction(e -> controller.declineVideoCallByUser(inc)
                    .whenComplete((v, err) -> Platform.runLater(() -> {
                        if (err != null) alert(Alert.AlertType.ERROR, "Decline Failed", FirebaseAuthService.extractUserMessage(err));
                        else refreshMyAppointments();
                    })));
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            HBox banner = new HBox(12, new VBox(2, hdr, meta), sp, acceptBtn, declineBtn);
            banner.setAlignment(Pos.CENTER_LEFT);
            banner.setPadding(new Insets(10, 14, 10, 14));
            banner.setStyle("-fx-background-color:#FEF3C7;-fx-border-color:#F59E0B;-fx-border-width:2;"
                    + "-fx-border-radius:10;-fx-background-radius:10;");
            incomingCallBannerHost.getChildren().add(banner);
        }
    }

    private void renderMyAppointments() {
        myListBox.getChildren().clear();
        String sf = myStatusFilter != null ? myStatusFilter.getValue() : "All";
        List<Appointment> shown = myAppointments.stream()
                .filter(a -> "All".equals(sf)
                        || sf.equalsIgnoreCase(a.getStatus())
                        || sf.equalsIgnoreCase(a.getDisplayStatus()))
                .toList();
        if (shown.isEmpty()) {
            Label empty = new Label("No appointments match this filter yet.");
            empty.setStyle("-fx-text-fill:#648078;-fx-font-size:13px;-fx-padding:20;");
            myListBox.getChildren().add(empty);
            return;
        }
        for (Appointment a : shown) {
            myListBox.getChildren().add(createAppointmentCard(a));
        }
    }

    private VBox createAppointmentCard(Appointment a) {
        Label id = new Label(a.getAppointmentId() + "  •  " + a.getConsultationTypeDisplay());
        id.setStyle("-fx-font-weight:bold;-fx-font-size:13.5px;-fx-text-fill:" + DARK_GREEN + ";");

        Label badge = new Label(a.getDisplayStatus());
        badge.setStyle("-fx-background-color:" + badgeColor(a.getStatus()) + ";-fx-text-fill:white;"
                + "-fx-font-weight:bold;-fx-font-size:11px;-fx-padding:4 10;-fx-background-radius:8;");
        HBox head = new HBox(10, id, new Region(), badge);
        HBox.setHgrow(head.getChildren().get(1), Priority.ALWAYS);
        head.setAlignment(Pos.CENTER_LEFT);

        Label info = new Label("Doctor: " + a.getDoctorName()
                + "   |   Pet: " + a.getAnimalSummary()
                + "\nDate & Time: " + a.getDate() + " • " + a.getTime()
                + "   |   Reason: " + a.getReason());
        info.setWrapText(true);
        info.setStyle("-fx-text-fill:#21483A;-fx-font-size:12.5px;");

        VBox card = new VBox(8, head, info);
        if (Appointment.STATUS_REJECTED.equals(a.getStatus()) && !a.getRejectionReason().isBlank()) {
            Label rej = new Label("Rejection reason: " + a.getRejectionReason());
            rej.setWrapText(true);
            rej.setStyle("-fx-text-fill:#991B1B;-fx-font-weight:bold;-fx-font-size:12px;");
            card.getChildren().add(rej);
        }
        if (Appointment.STATUS_RESCHEDULE_REQUESTED.equals(a.getStatus())) {
            Label prop = new Label("Proposed new schedule: " + a.getProposedDate() + " • " + a.getProposedTime());
            prop.setStyle("-fx-text-fill:#1D4ED8;-fx-font-weight:bold;-fx-font-size:12.5px;");
            Button acceptProp = new Button("✓ Accept Proposed Time");
            acceptProp.setStyle("-fx-background-color:" + GREEN + ";-fx-text-fill:white;-fx-font-weight:bold;-fx-background-radius:7;-fx-cursor:hand;");
            acceptProp.setOnAction(e -> controller.respondToReschedule(a, true)
                    .whenComplete((v, err) -> Platform.runLater(() -> {
                        if (err != null) alert(Alert.AlertType.ERROR, "Error", FirebaseAuthService.extractUserMessage(err));
                        else refreshMyAppointments();
                    })));
            Button declineProp = new Button("Decline & Cancel");
            declineProp.setStyle("-fx-background-color:#B93838;-fx-text-fill:white;-fx-font-weight:bold;-fx-background-radius:7;-fx-cursor:hand;");
            declineProp.setOnAction(e -> controller.respondToReschedule(a, false)
                    .whenComplete((v, err) -> Platform.runLater(() -> {
                        if (err != null) alert(Alert.AlertType.ERROR, "Error", FirebaseAuthService.extractUserMessage(err));
                        else refreshMyAppointments();
                    })));
            card.getChildren().addAll(prop, new HBox(8, acceptProp, declineProp));
        }

        HBox buttons = new HBox(8);
        if (a.isVideoConsultation() && a.isAcceptedOrApproved()) {
            String cs = a.getConsultationStatus();
            if (Appointment.CONSULT_ACTIVE.equals(cs) || Appointment.CONSULT_SCHEDULED.equals(cs)) {
                Button joinBtn = new Button(Appointment.CONSULT_ACTIVE.equals(cs)
                        ? "📹 Join Active Video Call" : "📹 Join Video Call");
                joinBtn.setStyle("-fx-background-color:#1B5E42;-fx-text-fill:white;-fx-font-weight:bold;"
                        + "-fx-background-radius:7;-fx-padding:6 12;-fx-cursor:hand;");
                joinBtn.setOnAction(e -> openUrl(a.getEffectiveMeetingUrl()));
                Button copyBtn = new Button("Copy Meeting Link");
                copyBtn.setStyle("-fx-background-color:#FFFFFF;-fx-text-fill:#1B5E42;-fx-border-color:#D4E9DC;"
                        + "-fx-font-weight:bold;-fx-background-radius:7;-fx-border-radius:7;-fx-padding:6 12;-fx-cursor:hand;");
                copyBtn.setOnAction(e -> com.techyuva.Services.JitsiMeetService.copyMeetingLink(a.getEffectiveMeetingUrl()));
                buttons.getChildren().addAll(joinBtn, copyBtn);
                if (Appointment.CONSULT_ACTIVE.equals(cs)) {
                    Button endBtn = new Button("End Call");
                    endBtn.setStyle("-fx-background-color:#B93838;-fx-text-fill:white;-fx-font-weight:bold;"
                            + "-fx-background-radius:7;-fx-padding:6 10;-fx-cursor:hand;");
                    endBtn.setOnAction(e -> controller.endVideoCallByUser(a)
                            .whenComplete((v, err) -> Platform.runLater(() -> {
                                if (err != null) alert(Alert.AlertType.ERROR, "Error", FirebaseAuthService.extractUserMessage(err));
                                else refreshMyAppointments();
                            })));
                    buttons.getChildren().add(endBtn);
                }
            } else if (a.isIncomingCallForUser()) {
                Button acceptCallBtn = new Button("✓ Accept & Join Call");
                acceptCallBtn.setStyle("-fx-background-color:#15803D;-fx-text-fill:white;-fx-font-weight:bold;"
                        + "-fx-background-radius:7;-fx-padding:6 12;-fx-cursor:hand;");
                acceptCallBtn.setOnAction(e -> {
                    acceptCallBtn.setDisable(true);
                    controller.acceptVideoCallByUser(a).whenComplete((roomUrl, err) -> Platform.runLater(() -> {
                        acceptCallBtn.setDisable(false);
                        if (err != null) {
                            alert(Alert.AlertType.ERROR, "Accept Failed", FirebaseAuthService.extractUserMessage(err));
                            return;
                        }
                        openUrl(roomUrl);
                        refreshMyAppointments();
                    }));
                });
                Button declineCallBtn = new Button("✕ Decline");
                declineCallBtn.setStyle("-fx-background-color:#B91C1C;-fx-text-fill:white;-fx-font-weight:bold;"
                        + "-fx-background-radius:7;-fx-padding:6 10;-fx-cursor:hand;");
                declineCallBtn.setOnAction(e -> controller.declineVideoCallByUser(a)
                        .whenComplete((v, err) -> Platform.runLater(() -> {
                            if (err != null) alert(Alert.AlertType.ERROR, "Decline Failed", FirebaseAuthService.extractUserMessage(err));
                            else refreshMyAppointments();
                        })));
                buttons.getChildren().addAll(acceptCallBtn, declineCallBtn);
            } else {
                Button reqCallBtn = new Button(a.isOutgoingCallByUser()
                        ? "📞 Calling Dr. (Ring Again)" : "📞 Request Video Call");
                reqCallBtn.setStyle("-fx-background-color:#087653;-fx-text-fill:white;-fx-font-weight:bold;"
                        + "-fx-background-radius:7;-fx-padding:6 12;-fx-cursor:hand;");
                reqCallBtn.setOnAction(e -> controller.requestVideoCallByUser(a)
                        .whenComplete((v, err) -> Platform.runLater(() -> {
                            if (err != null) alert(Alert.AlertType.ERROR, "Call Request Failed", FirebaseAuthService.extractUserMessage(err));
                            else {
                                alert(Alert.AlertType.INFORMATION, "Video Call Requested",
                                        "Incoming call notification sent to Dr. " + a.getDoctorName()
                                                + ". Once accepted, click 'Join Active Video Call' to connect.");
                                refreshMyAppointments();
                            }
                        })));
                buttons.getChildren().add(reqCallBtn);
                if (Appointment.CONSULT_DECLINED.equals(cs)) {
                    Label dec = new Label("Last call request declined by veterinarian.");
                    dec.setStyle("-fx-font-size:11.5px;-fx-text-fill:#991B1B;-fx-font-weight:bold;");
                    buttons.getChildren().add(dec);
                } else if (Appointment.CONSULT_ENDED.equals(cs)) {
                    Label endLbl = new Label("Previous call ended.");
                    endLbl.setStyle("-fx-font-size:11.5px;-fx-text-fill:#64748B;");
                    buttons.getChildren().add(endLbl);
                }
            }
        }

        if (!Appointment.STATUS_COMPLETED.equals(a.getStatus())
                && !Appointment.STATUS_CANCELLED.equals(a.getStatus())
                && !Appointment.STATUS_REJECTED.equals(a.getStatus())) {
            Button cancelBtn = new Button("Cancel Appointment");
            cancelBtn.setStyle("-fx-background-color:#FEE2E2;-fx-text-fill:#991B1B;-fx-font-weight:bold;"
                    + "-fx-background-radius:7;-fx-padding:6 10;-fx-cursor:hand;");
            cancelBtn.setOnAction(e -> controller.cancelAppointmentByUser(a)
                    .whenComplete((v, err) -> Platform.runLater(() -> {
                        if (err != null) alert(Alert.AlertType.ERROR, "Cancel Failed", FirebaseAuthService.extractUserMessage(err));
                        else refreshMyAppointments();
                    })));
            buttons.getChildren().add(cancelBtn);
        }
        if (!buttons.getChildren().isEmpty()) card.getChildren().add(buttons);

        card.setPadding(new Insets(16));
        card.setStyle("-fx-background-color:white;-fx-background-radius:14;-fx-border-color:" + BORDER + ";-fx-border-radius:14;");
        card.setEffect(new DropShadow(10, 0, 3, Color.rgb(6, 78, 59, 0.06)));
        return card;
    }

    private void openUrl(String url) {
        com.techyuva.Services.JitsiMeetService.openMeetingInBrowser(url);
    }

    private String badgeColor(String s) {
        return switch (s) {
            case Appointment.STATUS_ACCEPTED, Appointment.STATUS_APPROVED, Appointment.STATUS_CONFIRMED -> "#16804A";
            case Appointment.STATUS_RESCHEDULE_REQUESTED -> "#2563EB";
            case Appointment.STATUS_COMPLETED -> "#0F766E";
            case Appointment.STATUS_REJECTED, Appointment.STATUS_CANCELLED -> "#B91C1C";
            default -> "#B7791F";
        };
    }

    private VBox section(int number, String title, String subtitle, javafx.scene.Node content) {
        Label num = new Label(String.valueOf(number));
        num.setMinSize(28, 28); num.setPrefSize(28, 28); num.setAlignment(Pos.CENTER);
        num.setStyle("-fx-background-color:" + GREEN + ";-fx-text-fill:white;-fx-font-weight:bold;-fx-font-size:12.5px;-fx-background-radius:999;");
        Label t = new Label(title); t.setStyle("-fx-font-size:15.5px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");
        Label s = new Label(subtitle); s.setStyle("-fx-font-size:11.5px;-fx-text-fill:#648078;");
        HBox head = new HBox(11, num, new VBox(2, t, s));
        head.setAlignment(Pos.CENTER_LEFT);
        VBox card = new VBox(12, head, content);
        card.setPadding(new Insets(18));
        card.setStyle("-fx-background-color:white;-fx-background-radius:15;-fx-border-color:" + BORDER + ";-fx-border-radius:15;");
        card.setEffect(new DropShadow(12, 0, 3, Color.rgb(6, 78, 59, 0.06)));
        return card;
    }

    private GridPane grid() {
        GridPane g = new GridPane();
        g.setHgap(12); g.setVgap(11);
        for (int i = 0; i < 3; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setHgrow(Priority.ALWAYS);
            cc.setPercentWidth(33.33);
            cc.setMinWidth(0);
            g.getColumnConstraints().add(cc);
        }
        return g;
    }

    private VBox field(String labelText, javafx.scene.Node control) {
        return new VBox(5, label(labelText), control);
    }

    private Label label(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + TEXT + ";");
        return l;
    }

    private TextField input(String prompt) {
        TextField tf = new TextField();
        tf.setPromptText(prompt);
        tf.setPrefHeight(40);
        tf.setStyle(inputStyle());
        return tf;
    }

    private ComboBox<String> combo(String prompt, String... items) {
        ComboBox<String> c = new ComboBox<>();
        c.getItems().addAll(Arrays.asList(items));
        c.setPromptText(prompt);
        c.setMaxWidth(Double.MAX_VALUE);
        c.setPrefHeight(42);
        c.setStyle(inputStyle());
        return c;
    }

    private void styleAppointmentTabBtn(Button btn, boolean active, boolean hovered) {
        if (active) {
            btn.setStyle("-fx-background-color:" + (hovered ? "#066245" : GREEN)
                    + ";-fx-text-fill:white;-fx-font-size:13.5px;-fx-font-weight:bold;"
                    + "-fx-background-radius:9px;-fx-padding:8px 18px;-fx-cursor:hand;");
            btn.setEffect(new DropShadow(hovered ? 12 : 8, 0, 2, Color.rgb(8, 118, 83, hovered ? 0.34 : 0.24)));
        } else {
            btn.setStyle("-fx-background-color:" + (hovered ? "#EAF7F0" : "white")
                    + ";-fx-text-fill:" + DARK_GREEN + ";-fx-font-size:13.5px;-fx-font-weight:bold;"
                    + "-fx-border-color:" + (hovered ? GREEN : BORDER) + ";-fx-border-width:1.2px;"
                    + "-fx-border-radius:9px;-fx-background-radius:9px;-fx-padding:8px 18px;-fx-cursor:hand;");
            btn.setEffect(hovered ? new DropShadow(6, 0, 1, Color.rgb(8, 118, 83, 0.14)) : null);
        }
    }

    private String inputStyle() {
        return "-fx-background-color:#F8FCFA;-fx-border-color:" + BORDER
                + ";-fx-border-radius:10;-fx-background-radius:10;-fx-font-size:12.5px;-fx-padding:4 8;";
    }

    private void alert(Alert.AlertType type, String header, String content) {
        Alert a = new Alert(type);
        a.setTitle("JeevMitra - Appointments");
        a.setHeaderText(header);
        a.setContentText(content);
        a.showAndWait();
    }
}
