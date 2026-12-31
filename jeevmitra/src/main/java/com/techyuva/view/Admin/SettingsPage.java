
package com.techyuva.view.Admin;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

public class SettingsPage extends VBox {

    private final String green = "#075747";
    private final String darkGreen = "#034638";
    private final String background = "#F4FAF8";

    private TextField nameField;
    private TextField emailField;
    private TextField phoneField;

    private CheckBox rescueNotifications;
    private CheckBox complaintNotifications;
    private CheckBox appointmentNotifications;
    private CheckBox emailNotifications;

    private ComboBox<String> themeBox;
    private ComboBox<String> defaultStatusBox;

    public SettingsPage(Runnable backAction) {

        setSpacing(16);
        setPadding(new Insets(22, 26, 26, 26));
        setFillWidth(true);
        setStyle("-fx-background-color: " + AdminUiStyle.LIGHT_BG + ";");

        Label title = new Label("Settings");
        title.setStyle(
            "-fx-font-size: 27px;" +
            "-fx-font-weight: bold;" +
            "-fx-text-fill: " + AdminUiStyle.DEEP_TEAL + ";"
        );

        Label subtitle = new Label(
            "Manage your JeevMitra admin account and application preferences."
        );
        subtitle.setStyle(
            "-fx-font-size: 13px; -fx-text-fill: " + AdminUiStyle.MUTED_TEXT + ";"
        );

        // Back button removed per redesign requirements (sidebar navigation unchanged)
        VBox headerCard = new VBox(4, title, subtitle);
        headerCard.setPadding(new Insets(18, 22, 18, 22));
        AdminUiStyle.styleWhiteCard(headerCard);

        // ADMIN PROFILE
        nameField = new TextField("Admin");
        emailField = new TextField("admin@jeevmitra.com");
        phoneField = new TextField("");
        phoneField.setPromptText("Enter phone number");
        AdminUiStyle.styleInput(nameField);
        AdminUiStyle.styleInput(emailField);
        AdminUiStyle.styleInput(phoneField);

        GridPane profileGrid = new GridPane();
        profileGrid.setHgap(18);
        profileGrid.setVgap(14);
        ColumnConstraints pc1 = new ColumnConstraints();
        pc1.setPercentWidth(50);
        pc1.setHgrow(Priority.ALWAYS);
        ColumnConstraints pc2 = new ColumnConstraints();
        pc2.setPercentWidth(50);
        pc2.setHgrow(Priority.ALWAYS);
        profileGrid.getColumnConstraints().addAll(pc1, pc2);

        VBox nameBox = labeledField("Admin Name", nameField);
        VBox emailBox = labeledField("Email Address", emailField);
        VBox phoneBox = labeledField("Phone Number", phoneField);
        profileGrid.add(nameBox, 0, 0);
        profileGrid.add(emailBox, 1, 0);
        profileGrid.add(phoneBox, 0, 1);
        GridPane.setHgrow(nameBox, Priority.ALWAYS);
        GridPane.setHgrow(emailBox, Priority.ALWAYS);
        GridPane.setHgrow(phoneBox, Priority.ALWAYS);

        Button saveProfileButton = new Button("Save Profile");
        AdminUiStyle.stylePrimaryButton(saveProfileButton, AdminUiStyle.PRIMARY_TEAL, AdminUiStyle.DEEP_TEAL);
        saveProfileButton.setOnAction(e -> saveProfile());

        VBox profileCard = createCard(
            "Admin Profile",
            "Update your administrator account details.",
            profileGrid,
            saveProfileButton
        );

        // NOTIFICATION SETTINGS
        rescueNotifications = new CheckBox(
            "New rescue report notifications"
        );
        complaintNotifications = new CheckBox(
            "New complaint notifications"
        );
        appointmentNotifications = new CheckBox(
            "Appointment notifications"
        );
        emailNotifications = new CheckBox(
            "Email notifications"
        );

        rescueNotifications.setSelected(true);
        complaintNotifications.setSelected(true);
        appointmentNotifications.setSelected(true);
        emailNotifications.setSelected(false);

        for (CheckBox cb : new CheckBox[]{
                rescueNotifications, complaintNotifications,
                appointmentNotifications, emailNotifications}) {
            cb.setStyle("-fx-font-size:13px;-fx-text-fill:" + AdminUiStyle.DARK_TEXT + ";-fx-cursor:hand;");
        }

        VBox notificationOptions = new VBox(
            12,
            rescueNotifications,
            complaintNotifications,
            appointmentNotifications,
            emailNotifications
        );
        notificationOptions.setPadding(new Insets(4, 0, 4, 0));

        Button saveNotificationsButton = new Button(
            "Save Notifications"
        );
        AdminUiStyle.stylePrimaryButton(saveNotificationsButton, AdminUiStyle.PRIMARY_TEAL, AdminUiStyle.DEEP_TEAL);
        saveNotificationsButton.setOnAction(e ->
            showMessage(
                "Notifications",
                "Notification preferences saved for this session."
            )
        );

        VBox notificationCard = createCard(
            "Notifications",
            "Choose which notifications you want to receive.",
            notificationOptions,
            saveNotificationsButton
        );

        // SECURITY SETTINGS
        PasswordField currentPassword = new PasswordField();
        currentPassword.setPromptText("Current password");
        AdminUiStyle.styleInput(currentPassword);

        PasswordField newPassword = new PasswordField();
        newPassword.setPromptText("New password");
        AdminUiStyle.styleInput(newPassword);

        PasswordField confirmPassword = new PasswordField();
        confirmPassword.setPromptText("Confirm new password");
        AdminUiStyle.styleInput(confirmPassword);

        GridPane securityGrid = new GridPane();
        securityGrid.setHgap(18);
        securityGrid.setVgap(14);
        ColumnConstraints sc1 = new ColumnConstraints();
        sc1.setPercentWidth(50);
        sc1.setHgrow(Priority.ALWAYS);
        ColumnConstraints sc2 = new ColumnConstraints();
        sc2.setPercentWidth(50);
        sc2.setHgrow(Priority.ALWAYS);
        securityGrid.getColumnConstraints().addAll(sc1, sc2);

        VBox curPwBox = labeledField("Current Password", currentPassword);
        VBox newPwBox = labeledField("New Password", newPassword);
        VBox cfmPwBox = labeledField("Confirm Password", confirmPassword);
        securityGrid.add(curPwBox, 0, 0);
        securityGrid.add(newPwBox, 1, 0);
        securityGrid.add(cfmPwBox, 0, 1);

        Button changePasswordButton = new Button("Change Password");
        AdminUiStyle.stylePrimaryButton(changePasswordButton, AdminUiStyle.SLATE_BLUE, AdminUiStyle.DEEP_TEAL);

        changePasswordButton.setOnAction(e -> {

            if (currentPassword.getText().isEmpty()
                || newPassword.getText().isEmpty()
                || confirmPassword.getText().isEmpty()) {

                showMessage(
                    "Missing Information",
                    "Please fill in all password fields."
                );
                return;
            }

            if (newPassword.getText().length() < 8) {
                showMessage(
                    "Invalid Password",
                    "New password must contain at least 8 characters."
                );
                return;
            }

            if (!newPassword.getText().equals(
                    confirmPassword.getText())) {

                showMessage(
                    "Password Mismatch",
                    "New password and confirm password do not match."
                );
                return;
            }

            showMessage(
                "Demo Only",
                "Password validation succeeded. Actual password changes "
                + "require authentication and backend integration."
            );

            currentPassword.clear();
            newPassword.clear();
            confirmPassword.clear();
        });

        VBox securityCard = createCard(
            "Security",
            "Password validation demo. No real password is changed.",
            securityGrid,
            changePasswordButton
        );

        // APPLICATION PREFERENCES
        themeBox = new ComboBox<>();
        themeBox.getItems().addAll(
            "Green Theme",
            "Light Theme",
            "Dark Theme"
        );
        themeBox.setValue("Green Theme");
        themeBox.setMaxWidth(Double.MAX_VALUE);
        AdminUiStyle.styleInput(themeBox);

        defaultStatusBox = new ComboBox<>();
        defaultStatusBox.getItems().addAll(
            "Pending",
            "In Progress"
        );
        defaultStatusBox.setValue("Pending");
        defaultStatusBox.setMaxWidth(Double.MAX_VALUE);
        AdminUiStyle.styleInput(defaultStatusBox);

        GridPane preferencesGrid = new GridPane();
        preferencesGrid.setHgap(18);
        preferencesGrid.setVgap(14);
        ColumnConstraints pr1 = new ColumnConstraints();
        pr1.setPercentWidth(50);
        pr1.setHgrow(Priority.ALWAYS);
        ColumnConstraints pr2 = new ColumnConstraints();
        pr2.setPercentWidth(50);
        pr2.setHgrow(Priority.ALWAYS);
        preferencesGrid.getColumnConstraints().addAll(pr1, pr2);

        preferencesGrid.add(labeledField("Theme Preference", themeBox), 0, 0);
        preferencesGrid.add(labeledField("Default Rescue Status", defaultStatusBox), 1, 0);

        Button savePreferencesButton = new Button(
            "Save Preferences"
        );
        AdminUiStyle.stylePrimaryButton(savePreferencesButton, AdminUiStyle.PRIMARY_TEAL, AdminUiStyle.DEEP_TEAL);

        savePreferencesButton.setOnAction(e ->
            showMessage(
                "Preferences",
                "Theme: " + themeBox.getValue()
                + "\nDefault Rescue Status: "
                + defaultStatusBox.getValue()
                + "\n\nThese preferences are currently for demonstration."
            )
        );

        VBox preferencesCard = createCard(
            "Application Preferences",
            "Choose your preferred theme and default rescue status.",
            preferencesGrid,
            savePreferencesButton
        );

        // SYSTEM INFORMATION
        Label appName = new Label("Application: JeevMitra");
        appName.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DARK_TEXT + ";");
        Label appVersion = new Label("Version: 1.0");
        appVersion.setStyle("-fx-font-size:13px;-fx-text-fill:" + AdminUiStyle.DARK_TEXT + ";");
        Label databaseStatus = new Label(
            "Database: Not connected on this page"
        );
        databaseStatus.setStyle("-fx-font-size:13px;-fx-text-fill:" + AdminUiStyle.MUTED_TEXT + ";");

        VBox systemInfo = new VBox(
            8, appName, appVersion, databaseStatus
        );

        VBox systemCard = createCard(
            "System Information",
            "Application details.",
            systemInfo
        );

        VBox content = new VBox(
            16,
            headerCard,
            profileCard,
            notificationCard,
            securityCard,
            preferencesCard,
            systemCard
        );
        content.setPadding(new Insets(0, 6, 20, 0));
        content.setStyle("-fx-background-color: " + AdminUiStyle.LIGHT_BG + ";");

        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.setFitToWidth(true);
        scrollPane.setPannable(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setStyle(
            "-fx-background: " + AdminUiStyle.LIGHT_BG + ";" +
            "-fx-background-color: " + AdminUiStyle.LIGHT_BG + ";" +
            "-fx-border-color: transparent;"
        );

        getChildren().clear();
        getChildren().add(scrollPane);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);
    }

    private VBox labeledField(String labelText, Control control) {
        Label lbl = new Label(labelText);
        lbl.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DARK_TEXT + ";");
        control.setMaxWidth(Double.MAX_VALUE);
        VBox box = new VBox(6, lbl, control);
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    private VBox createCard(
            String titleText,
            String description,
            javafx.scene.Node content,
            javafx.scene.Node... actions) {

        Label title = new Label(titleText);
        title.setStyle(
                "-fx-font-size: 18px;" +
                        "-fx-font-weight: bold;" +
                        "-fx-text-fill: " + AdminUiStyle.DEEP_TEAL + ";");

        Label subtitle = new Label(description);
        subtitle.setStyle(
                "-fx-font-size: 12.5px; -fx-text-fill: " + AdminUiStyle.MUTED_TEXT + ";");

        VBox card = new VBox(14);
        card.setPadding(new Insets(20, 22, 20, 22));
        card.setMaxWidth(Double.MAX_VALUE);
        AdminUiStyle.styleWhiteCard(card);

        card.getChildren().addAll(new VBox(3, title, subtitle), content);
        card.getChildren().addAll(actions);

        return card;
    }

    private String buttonStyle() {
        return "-fx-background-color: " + green + ";" +
                "-fx-text-fill: white;" +
                "-fx-padding: 9 15;" +
                "-fx-background-radius: 6;" +
                "-fx-cursor: hand;";
    }

    private void saveProfile() {

        if (nameField.getText().trim().isEmpty()
                || emailField.getText().trim().isEmpty()) {

            showMessage(
                    "Missing Information",
                    "Admin name and email are required.");
            return;
        }

        showMessage(
                "Profile",
                "Profile details validated.\n\n"
                        + "Name: " + nameField.getText()
                        + "\nEmail: " + emailField.getText()
                        + "\nPhone: " + phoneField.getText()
                        + "\n\nSaving permanently requires database integration.");
    }

    private void showMessage(String title, String message) {

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();

    }

}
