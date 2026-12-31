package com.techyuva.view.User;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.controller.EmergencyContactController;
import com.techyuva.controller.EmergencyContactController.CallResult;
import com.techyuva.model.EmergencyContact;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.function.Consumer;

/**
 * Reusable JeevMitra-styled JavaFX dialogs for managing and calling the user's
 * personal emergency contact (Set / Edit / Remove / Call Now / Copy Number).
 */
public final class EmergencyContactDialog {

    private static final String PRIMARY_GREEN = "#145A43";
    private static final String DANGER_RED = "#D63031";
    private static final String BORDER_COLOR = "#DCEAE5";
    private static final String MUTED_TEXT = "#668078";

    private EmergencyContactDialog() {
        // Utility class
    }

    /**
     * Opens the "Set Emergency Contact" / "Edit Emergency Contact" dialog.
     * Supports saving to Firebase users/{uid} and removing after confirmation.
     */
    public static void showSetOrEditDialog(
            Window owner,
            EmergencyContact existing,
            EmergencyContactController controller,
            Consumer<EmergencyContact> onSaved,
            Runnable onRemoved
    ) {
        boolean isEdit = existing != null && existing.getPhoneNumber() != null
                && !existing.getPhoneNumber().isBlank();

        Stage dialog = createStyledModal(owner, isEdit ? "Edit Emergency Contact" : "Set Emergency Contact");

        Label heading = new Label(isEdit ? "Edit Emergency Contact" : "Set Emergency Contact");
        heading.setStyle("-fx-font-size:19px;-fx-font-weight:bold;-fx-text-fill:" + PRIMARY_GREEN + ";");

        Label subtitle = new Label("Saved privately to your JeevMitra account for quick access.");
        subtitle.setWrapText(true);
        subtitle.setStyle("-fx-font-size:12.5px;-fx-text-fill:" + MUTED_TEXT + ";");

        Label nameLbl = fieldLabel("Contact Name *");
        TextField nameField = new TextField(isEdit && existing.getContactName() != null ? existing.getContactName() : "");
        nameField.setPromptText("e.g., Dr. Sharma or Family Member");
        styleField(nameField);

        Label phoneLbl = fieldLabel("Phone Number *");
        TextField phoneField = new TextField(isEdit ? existing.getPhoneNumber() : "");
        phoneField.setPromptText("e.g., +91 9876543210 or 9876543210");
        styleField(phoneField);

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(18, 18);
        spinner.setMaxSize(18, 18);
        spinner.setVisible(false);
        spinner.setManaged(false);

        Label statusLabel = new Label("");
        statusLabel.setWrapText(true);
        statusLabel.setStyle("-fx-font-size:12px;-fx-text-fill:" + DANGER_RED + ";-fx-font-weight:bold;");
        HBox statusRow = new HBox(8, spinner, statusLabel);
        statusRow.setAlignment(Pos.CENTER_LEFT);

        Button saveBtn = styledButton("Save Contact", PRIMARY_GREEN, "white");
        Button cancelBtn = outlinedButton("Cancel");
        Button removeBtn = styledButton("Remove Contact", DANGER_RED, "white");
        removeBtn.setVisible(isEdit);
        removeBtn.setManaged(isEdit);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox actions = new HBox(10, removeBtn, spacer, cancelBtn, saveBtn);
        actions.setAlignment(Pos.CENTER_RIGHT);

        cancelBtn.setOnAction(e -> dialog.close());

        saveBtn.setOnAction(e -> {
            String name = nameField.getText() == null ? "" : nameField.getText().trim();
            String phone = phoneField.getText() == null ? "" : phoneField.getText().trim();

            String validationError = EmergencyContactController.validateContactInput(name, phone);
            if (validationError != null) {
                statusLabel.setStyle("-fx-font-size:12px;-fx-text-fill:" + DANGER_RED + ";-fx-font-weight:bold;");
                statusLabel.setText(validationError);
                return;
            }

            setBusy(true, "Saving to Firebase...", spinner, statusLabel, saveBtn, cancelBtn, removeBtn);
            controller.saveEmergencyContact(name, phone)
                    .whenComplete((saved, err) -> Platform.runLater(() -> {
                        setBusy(false, "", spinner, statusLabel, saveBtn, cancelBtn, removeBtn);
                        if (err != null) {
                            statusLabel.setStyle("-fx-font-size:12px;-fx-text-fill:" + DANGER_RED + ";-fx-font-weight:bold;");
                            statusLabel.setText(FirebaseAuthService.extractUserMessage(err));
                            return;
                        }
                        if (onSaved != null) {
                            onSaved.accept(saved);
                        }
                        dialog.close();
                    }));
        });

        removeBtn.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
            confirm.initOwner(dialog);
            confirm.setTitle("Remove Emergency Contact");
            confirm.setHeaderText("Remove your saved emergency contact?");
            confirm.setContentText("This will remove " + existing.getContactName()
                    + " (" + existing.getPhoneNumber() + ") from your profile.");
            if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
                return;
            }
            setBusy(true, "Removing from Firebase...", spinner, statusLabel, saveBtn, cancelBtn, removeBtn);
            controller.removeEmergencyContact()
                    .whenComplete((ignored, err) -> Platform.runLater(() -> {
                        setBusy(false, "", spinner, statusLabel, saveBtn, cancelBtn, removeBtn);
                        if (err != null) {
                            statusLabel.setStyle("-fx-font-size:12px;-fx-text-fill:" + DANGER_RED + ";-fx-font-weight:bold;");
                            statusLabel.setText(FirebaseAuthService.extractUserMessage(err));
                            return;
                        }
                        if (onRemoved != null) {
                            onRemoved.run();
                        }
                        dialog.close();
                    }));
        });

        VBox card = new VBox(12,
                heading, subtitle,
                new VBox(5, nameLbl, nameField),
                new VBox(5, phoneLbl, phoneField),
                statusRow,
                actions);
        card.setPadding(new Insets(22));
        card.setPrefWidth(420);
        card.setStyle("-fx-background-color:white;-fx-background-radius:16px;-fx-border-color:"
                + BORDER_COLOR + ";-fx-border-radius:16px;");

        Scene scene = new Scene(card);
        scene.setFill(Color.TRANSPARENT);
        dialog.setScene(scene);
        dialog.showAndWait();
    }

    /**
     * Opens the Call Emergency Contact confirmation dialog with:
     * Call Now, Copy Number, Edit Contact, and Cancel.
     */
    public static void showCallConfirmationDialog(
            Window owner,
            EmergencyContact contact,
            EmergencyContactController controller,
            Consumer<EmergencyContact> onUpdated,
            Runnable onRemoved
    ) {
        if (contact == null) {
            showSetOrEditDialog(owner, null, controller, onSavedAdapter(onUpdated), onRemoved);
            return;
        }

        Stage dialog = createStyledModal(owner, "Emergency Contact");

        Label title = new Label("Emergency Contact");
        title.setStyle("-fx-font-size:19px;-fx-font-weight:bold;-fx-text-fill:" + PRIMARY_GREEN + ";");

        Label nameLbl = new Label(contact.getContactName() == null || contact.getContactName().isBlank()
                ? "Emergency Contact" : contact.getContactName());
        nameLbl.setStyle("-fx-font-size:17px;-fx-font-weight:bold;-fx-text-fill:#153F36;");

        Label phoneLbl = new Label(contact.getPhoneNumber());
        phoneLbl.setStyle("-fx-font-size:20px;-fx-font-weight:bold;-fx-text-fill:" + DANGER_RED + ";");

        VBox infoBox = new VBox(4, nameLbl, phoneLbl);
        infoBox.setPadding(new Insets(14));
        infoBox.setStyle("-fx-background-color:#FDECEA;-fx-background-radius:12px;-fx-border-color:#F5B7B1;-fx-border-radius:12px;");

        Label feedbackLabel = new Label("");
        feedbackLabel.setWrapText(true);
        feedbackLabel.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + PRIMARY_GREEN + ";");

        Button callNowBtn = styledButton("Call Now", PRIMARY_GREEN, "white");
        Button copyBtn = outlinedButton("Copy Number");
        Button editBtn = outlinedButton("Edit Contact");
        Button cancelBtn = outlinedButton("Cancel");

        callNowBtn.setMaxWidth(Double.MAX_VALUE);
        copyBtn.setMaxWidth(Double.MAX_VALUE);
        editBtn.setMaxWidth(Double.MAX_VALUE);
        cancelBtn.setMaxWidth(Double.MAX_VALUE);

        HBox row1 = new HBox(10, callNowBtn, copyBtn);
        HBox.setHgrow(callNowBtn, Priority.ALWAYS);
        HBox.setHgrow(copyBtn, Priority.ALWAYS);

        HBox row2 = new HBox(10, editBtn, cancelBtn);
        HBox.setHgrow(editBtn, Priority.ALWAYS);
        HBox.setHgrow(cancelBtn, Priority.ALWAYS);

        callNowBtn.setOnAction(e -> {
            CallResult result = controller.initiateCall(contact);
            if (result.status() == EmergencyContactController.CallStatus.HANDED_OFF_TO_DIALER) {
                feedbackLabel.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + PRIMARY_GREEN + ";");
                feedbackLabel.setText("System calling application opened. Please confirm and start the call there.");
            } else {
                showFallbackAlert(dialog, result);
            }
        });

        copyBtn.setOnAction(e -> {
            copyUsingJavaFxClipboard(contact.getPhoneNumber());
            feedbackLabel.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + PRIMARY_GREEN + ";");
            feedbackLabel.setText("Phone number copied successfully!");
        });

        editBtn.setOnAction(e -> {
            dialog.close();
            showSetOrEditDialog(owner, contact, controller, onUpdated, onRemoved);
        });

        cancelBtn.setOnAction(e -> dialog.close());

        VBox card = new VBox(14, title, infoBox, feedbackLabel, row1, row2);
        card.setPadding(new Insets(22));
        card.setPrefWidth(400);
        card.setStyle("-fx-background-color:white;-fx-background-radius:16px;-fx-border-color:"
                + BORDER_COLOR + ";-fx-border-radius:16px;");

        dialog.setScene(new Scene(card));
        dialog.showAndWait();
    }

    private static void showFallbackAlert(Window owner, CallResult result) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle("Emergency Help");
        alert.setHeaderText(result.hasCopyablePhoneNumber()
                ? "Emergency Contact: " + result.phoneNumber()
                : "Emergency Contact Unavailable");
        alert.setContentText(result.message());

        if (result.hasCopyablePhoneNumber()) {
            ButtonType copyType = new ButtonType("Copy Number");
            alert.getButtonTypes().setAll(copyType, ButtonType.CLOSE);
            alert.showAndWait().ifPresent(choice -> {
                if (choice == copyType) {
                    copyUsingJavaFxClipboard(result.phoneNumber());
                    Alert copied = new Alert(Alert.AlertType.INFORMATION);
                    if (owner != null) {
                        copied.initOwner(owner);
                    }
                    copied.setTitle("Copied");
                    copied.setHeaderText(null);
                    copied.setContentText("Phone number copied successfully!");
                    copied.showAndWait();
                }
            });
        } else {
            alert.showAndWait();
        }
    }

    public static void copyUsingJavaFxClipboard(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.isBlank()) {
            return;
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(phoneNumber.trim());
        Clipboard.getSystemClipboard().setContent(content);
    }

    private static Consumer<EmergencyContact> onSavedAdapter(Consumer<EmergencyContact> cb) {
        return cb;
    }

    private static Stage createStyledModal(Window owner, String title) {
        Stage stage = new Stage();
        stage.setTitle(title);
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.setResizable(false);
        if (owner != null) {
            stage.initOwner(owner);
        }
        return stage;
    }

    private static void setBusy(
            boolean busy,
            String message,
            ProgressIndicator spinner,
            Label statusLabel,
            Button saveBtn,
            Button cancelBtn,
            Button removeBtn
    ) {
        spinner.setVisible(busy);
        spinner.setManaged(busy);
        statusLabel.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + PRIMARY_GREEN + ";");
        statusLabel.setText(message);
        saveBtn.setDisable(busy);
        cancelBtn.setDisable(busy);
        removeBtn.setDisable(busy);
    }

    private static Label fieldLabel(String text) {
        Label lbl = new Label(text);
        lbl.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#153F36;");
        return lbl;
    }

    private static void styleField(TextField tf) {
        tf.setPrefHeight(40);
        tf.setStyle(
                "-fx-background-color:#F8FCFA;" +
                "-fx-border-color:" + BORDER_COLOR + ";" +
                "-fx-border-radius:10px;" +
                "-fx-background-radius:10px;" +
                "-fx-padding:8px 12px;" +
                "-fx-font-size:13.5px;"
        );
    }

    private static Button styledButton(String text, String bg, String fg) {
        Button btn = new Button(text);
        btn.setStyle(
                "-fx-background-color:" + bg + ";" +
                "-fx-text-fill:" + fg + ";" +
                "-fx-font-size:13px;" +
                "-fx-font-weight:bold;" +
                "-fx-background-radius:10px;" +
                "-fx-padding:9px 14px;" +
                "-fx-cursor:hand;"
        );
        return btn;
    }

    private static Button outlinedButton(String text) {
        Button btn = new Button(text);
        btn.setStyle(
                "-fx-background-color:white;" +
                "-fx-text-fill:" + PRIMARY_GREEN + ";" +
                "-fx-font-size:13px;" +
                "-fx-font-weight:bold;" +
                "-fx-border-color:" + PRIMARY_GREEN + ";" +
                "-fx-border-radius:10px;" +
                "-fx-background-radius:10px;" +
                "-fx-padding:9px 14px;" +
                "-fx-cursor:hand;"
        );
        return btn;
    }
}
