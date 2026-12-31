package com.techyuva.view.User;

import com.techyuva.Services.CloudinaryService;
import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.dao.PetDao;
import com.techyuva.model.PetRecord;

import javafx.animation.FadeTransition;
import javafx.animation.ScaleTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public class AddPetPage {

    private static final String PRIMARY_DARK_GREEN = "#1B5E42";
    private static final String INPUT_STYLE =
            "-fx-background-color:#F8FCFA;" +
            "-fx-border-color:#DCEAE5;" +
            "-fx-border-radius:10px;" +
            "-fx-background-radius:10px;" +
            "-fx-padding:9px 12px;" +
            "-fx-font-size:13.5px;" +
            "-fx-text-fill:#153F36;";
    private static final String INPUT_ERROR_STYLE =
            "-fx-background-color:#FEF2F2;" +
            "-fx-border-color:#DC2626;" +
            "-fx-border-width:1.4;" +
            "-fx-border-radius:10px;" +
            "-fx-background-radius:10px;" +
            "-fx-padding:9px 12px;" +
            "-fx-font-size:13.5px;" +
            "-fx-text-fill:#153F36;";
    private static final String DATE_STYLE =
            "-fx-background-color:#F8FCFA;-fx-border-color:#DCEAE5;" +
            "-fx-border-radius:10px;-fx-background-radius:10px;-fx-font-size:13.5px;";
    private static final String DATE_ERROR_STYLE =
            "-fx-background-color:#FEF2F2;-fx-border-color:#DC2626;-fx-border-width:1.4;" +
            "-fx-border-radius:10px;-fx-background-radius:10px;-fx-font-size:13.5px;";

    private static final Path LOCAL_PET_PHOTO_DIR =
            Path.of(System.getProperty("user.home"), ".jeevmitra", "pets");

    private final PetDao petDao = new PetDao();
    private final CloudinaryService cloudinaryService = new CloudinaryService();

    private File selectedPhotoFile;

    public Scene getAddPetScene(Runnable backtoHome) {
        selectedPhotoFile = null;

        // ---------- HEADER ----------
        Text title = new Text("🐾  Add Pet");
        title.setStyle("-fx-font-size:26px;-fx-font-weight:bold;-fx-fill:#145a41;");
        Text subtitle = new Text("Register your pet's details and upcoming vaccination schedule.");
        subtitle.setStyle("-fx-font-size:13px;-fx-fill:#668078;");
        VBox headerText = new VBox(3, title, subtitle);
        HBox headerRow = new HBox(headerText);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        // ---------- PET PHOTO UPLOAD SECTION ----------
        Image placeholderImg = loadPlaceholderPaw();
        ImageView previewView = new ImageView(placeholderImg);
        previewView.setFitWidth(36);
        previewView.setFitHeight(36);
        previewView.setPreserveRatio(true);
        previewView.setSmooth(true);

        StackPane previewFrame = new StackPane(previewView);
        previewFrame.setPrefSize(78, 78);
        previewFrame.setMinSize(78, 78);
        previewFrame.setMaxSize(78, 78);
        previewFrame.setAlignment(Pos.CENTER);
        previewFrame.setStyle("-fx-background-color:#EEF7F3;-fx-border-color:#CBE3D9;"
                + "-fx-border-width:1.4;-fx-border-radius:14px;-fx-background-radius:14px;");
        Rectangle previewClip = new Rectangle(76, 76);
        previewClip.setArcWidth(24);
        previewClip.setArcHeight(24);
        previewFrame.setClip(previewClip);

        Label photoTitle = new Label("Pet Photo (Optional)");
        photoTitle.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:#245B4B;");
        Label photoHint = new Label("PNG, JPG, or JPEG — displayed on your Dashboard pet card.");
        photoHint.setWrapText(true);
        photoHint.setStyle("-fx-font-size:12px;-fx-text-fill:#668078;");

        Button uploadPhotoBtn = new Button("Upload Photo");
        uploadPhotoBtn.setPrefHeight(38);
        uploadPhotoBtn.setCursor(Cursor.HAND);
        String uploadNormal = "-fx-background-color:" + PRIMARY_DARK_GREEN + ";-fx-text-fill:white;"
                + "-fx-font-size:13px;-fx-font-weight:bold;-fx-background-radius:9px;"
                + "-fx-padding:0 18;-fx-cursor:hand;";
        String uploadHover = "-fx-background-color:#144933;-fx-text-fill:white;"
                + "-fx-font-size:13px;-fx-font-weight:bold;-fx-background-radius:9px;"
                + "-fx-padding:0 18;-fx-cursor:hand;";
        uploadPhotoBtn.setStyle(uploadNormal);
        uploadPhotoBtn.setOnMouseEntered(e -> uploadPhotoBtn.setStyle(uploadHover));
        uploadPhotoBtn.setOnMouseExited(e -> uploadPhotoBtn.setStyle(uploadNormal));

        Button clearPhotoBtn = new Button("Remove");
        clearPhotoBtn.setPrefHeight(38);
        clearPhotoBtn.setCursor(Cursor.HAND);
        clearPhotoBtn.setVisible(false);
        clearPhotoBtn.setManaged(false);
        clearPhotoBtn.setStyle("-fx-background-color:#F1F5F9;-fx-text-fill:#475569;"
                + "-fx-font-size:12.5px;-fx-font-weight:bold;-fx-border-color:#CBD5E1;"
                + "-fx-border-radius:9px;-fx-background-radius:9px;-fx-padding:0 14;-fx-cursor:hand;");

        Runnable resetPreview = () -> {
            selectedPhotoFile = null;
            previewView.setImage(placeholderImg);
            previewView.setFitWidth(36);
            previewView.setFitHeight(36);
            previewView.setClip(null);
            clearPhotoBtn.setVisible(false);
            clearPhotoBtn.setManaged(false);
            photoHint.setText("PNG, JPG, or JPEG — displayed on your Dashboard pet card.");
        };

        clearPhotoBtn.setOnAction(e -> resetPreview.run());

        uploadPhotoBtn.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Select Pet Photo");
            chooser.getExtensionFilters().add(
                    new FileChooser.ExtensionFilter("Image Files (*.png, *.jpg, *.jpeg)",
                            "*.png", "*.jpg", "*.jpeg"));
            File chosen = chooser.showOpenDialog(
                    uploadPhotoBtn.getScene() != null ? uploadPhotoBtn.getScene().getWindow() : null);
            if (chosen == null) {
                return; // Cancelled — keep previous preview unchanged
            }
            String lowerName = chosen.getName().toLowerCase(Locale.ROOT);
            if (!lowerName.endsWith(".png") && !lowerName.endsWith(".jpg") && !lowerName.endsWith(".jpeg")) {
                showAlert(Alert.AlertType.ERROR, "Invalid Image",
                        "Please select a valid PNG, JPG, or JPEG image file.");
                return;
            }
            try {
                Image img = new Image(chosen.toURI().toString());
                if (img.isError() || img.getWidth() <= 0 || img.getHeight() <= 0) {
                    throw new IllegalArgumentException("Unreadable or corrupted image file.");
                }
                selectedPhotoFile = chosen;
                previewView.setImage(img);
                previewView.setFitWidth(74);
                previewView.setFitHeight(74);
                previewView.setPreserveRatio(true);
                previewView.setSmooth(true);
                Rectangle imgClip = new Rectangle(74, 74);
                imgClip.setArcWidth(22);
                imgClip.setArcHeight(22);
                previewView.setClip(imgClip);
                clearPhotoBtn.setVisible(true);
                clearPhotoBtn.setManaged(true);
                photoHint.setText("Selected: " + chosen.getName());
                System.out.println("[AddPet] Pet photo selected: " + chosen.getName());
            } catch (Exception ex) {
                System.err.println("[AddPet] Failed to load selected image: " + ex.getMessage());
                ex.printStackTrace();
                showAlert(Alert.AlertType.ERROR, "Invalid Image",
                        "Could not load the selected image file. Please choose another PNG, JPG, or JPEG photo.");
            }
        });

        HBox photoBtnRow = new HBox(8, uploadPhotoBtn, clearPhotoBtn);
        photoBtnRow.setAlignment(Pos.CENTER_LEFT);
        VBox photoMeta = new VBox(5, photoTitle, photoHint, photoBtnRow);
        photoMeta.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(photoMeta, Priority.ALWAYS);

        HBox photoSection = new HBox(16, previewFrame, photoMeta);
        photoSection.setAlignment(Pos.CENTER_LEFT);
        photoSection.setPadding(new Insets(12, 14, 12, 14));
        photoSection.setStyle("-fx-background-color:#F7FCFA;-fx-border-color:#DCEAE5;"
                + "-fx-border-radius:12px;-fx-background-radius:12px;");

        // ---------- PET NAME ----------
        Text lblPetName = label("Pet Name");
        TextField inPetName = new TextField();
        inPetName.setPromptText("Enter pet name");
        inPetName.setPrefHeight(40);
        inPetName.setMaxWidth(Double.MAX_VALUE);
        inPetName.setStyle(INPUT_STYLE);
        inPetName.textProperty().addListener((o, ov, nv) -> inPetName.setStyle(INPUT_STYLE));
        VBox petNameField = new VBox(6, lblPetName, inPetName);

        // ---------- BREED ----------
        Text lblBreed = label("Breed");
        TextField inBreed = new TextField();
        inBreed.setPromptText("Golden Retriever / Persian Cat ...");
        inBreed.setPrefHeight(40);
        inBreed.setMaxWidth(Double.MAX_VALUE);
        inBreed.setStyle(INPUT_STYLE);
        inBreed.textProperty().addListener((o, ov, nv) -> inBreed.setStyle(INPUT_STYLE));
        VBox breedField = new VBox(6, lblBreed, inBreed);

        // ---------- AGE ----------
        Text lblAge = label("Age");
        TextField inAge = new TextField();
        inAge.setPromptText("3 years");
        inAge.setPrefHeight(40);
        inAge.setMaxWidth(Double.MAX_VALUE);
        inAge.setStyle(INPUT_STYLE);
        inAge.textProperty().addListener((o, ov, nv) -> inAge.setStyle(INPUT_STYLE));
        VBox ageField = new VBox(6, lblAge, inAge);

        // ---------- NEXT VACCINATION DATE ----------
        Text lblNextVaccinationDate = label("Next Vaccination Date");
        DatePicker inNextVaccinationDate = new DatePicker();
        inNextVaccinationDate.setPromptText("Select date");
        inNextVaccinationDate.setPrefHeight(40);
        inNextVaccinationDate.setMaxWidth(Double.MAX_VALUE);
        inNextVaccinationDate.setStyle(DATE_STYLE);
        inNextVaccinationDate.valueProperty().addListener((o, ov, nv) -> inNextVaccinationDate.setStyle(DATE_STYLE));
        VBox dateField = new VBox(6, lblNextVaccinationDate, inNextVaccinationDate);

        // ---------- MESSAGE (success / error) ----------
        Text status = new Text();
        status.setWrappingWidth(600);
        status.setStyle("-fx-font-size:13px;-fx-font-weight:bold;");

        // ---------- SUBMIT BUTTON ----------
        Button submit = new Button("Save Pet");
        submit.setMaxWidth(Double.MAX_VALUE);
        submit.setPrefHeight(44);
        submit.setStyle("-fx-background-color:#1e6b4f;-fx-text-fill:white;-fx-font-size:14px;"
                + "-fx-font-weight:bold;-fx-background-radius:10px;-fx-padding:10px 22px;-fx-cursor:hand;");

        ScaleTransition hoverIn = new ScaleTransition(Duration.millis(120), submit);
        hoverIn.setToX(1.015);
        hoverIn.setToY(1.015);
        ScaleTransition hoverOut = new ScaleTransition(Duration.millis(120), submit);
        hoverOut.setToX(1.0);
        hoverOut.setToY(1.0);
        submit.setOnMouseEntered(e -> { hoverOut.stop(); hoverIn.playFromStart(); });
        submit.setOnMouseExited(e -> { hoverIn.stop(); hoverOut.playFromStart(); });

        submit.setOnAction(e -> {
            System.out.println("[AddPet] Save Pet button clicked");
            System.out.println("[AddPet] Validating pet information");

            String vPetName = inPetName.getText() == null ? "" : inPetName.getText().trim();
            String vBreed = inBreed.getText() == null ? "" : inBreed.getText().trim();
            String vAge = inAge.getText() == null ? "" : inAge.getText().trim();
            LocalDate vDate = inNextVaccinationDate.getValue();

            inPetName.setStyle(INPUT_STYLE);
            inBreed.setStyle(INPUT_STYLE);
            inAge.setStyle(INPUT_STYLE);
            inNextVaccinationDate.setStyle(DATE_STYLE);

            if (vPetName.isEmpty()) {
                markInvalid(inPetName, INPUT_ERROR_STYLE, status, "Please enter your pet name.");
                return;
            }
            if (vBreed.isEmpty()) {
                markInvalid(inBreed, INPUT_ERROR_STYLE, status, "Please enter a valid breed.");
                return;
            }
            if (vAge.isEmpty() || !vAge.matches(".*\\d+.*")) {
                markInvalid(inAge, INPUT_ERROR_STYLE, status, "Please enter a valid age (e.g., 3 years or 8 months).");
                return;
            }
            if (vDate == null) {
                markInvalid(inNextVaccinationDate, DATE_ERROR_STYLE, status, "Please select a valid vaccination date.");
                return;
            }

            SessionManager session = SessionManager.getInstance();
            String uid = session.getCurrentUser();
            String idToken = session.getIdToken();
            if (uid == null || uid.isBlank() || idToken == null || idToken.isBlank()) {
                String msg = "Please sign in to save your pet to your account.";
                status.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-fill:#B91C1C;");
                status.setText(msg);
                showAlert(Alert.AlertType.WARNING, "Sign In Required", msg);
                return;
            }
            System.out.println("[AddPet] Logged-in user UID retrieved");

            String petId = PetRecord.generatePetId();
            File photoToSave = selectedPhotoFile;
            submit.setDisable(true);
            uploadPhotoBtn.setDisable(true);
            clearPhotoBtn.setDisable(true);
            status.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-fill:#1e6b4f;");
            status.setText(photoToSave != null ? "Uploading pet photo and saving..." : "Saving pet to Firebase...");

            persistPetPhoto(photoToSave, petId)
                    .thenCompose(savedPhotoRef -> {
                        System.out.println("[AddPet] Saving pet record (" + petId + ")");
                        PetRecord record = new PetRecord(
                                petId,
                                uid.trim(),
                                vPetName,
                                vBreed,
                                vAge,
                                vDate.toString(),
                                savedPhotoRef,
                                "",
                                ""
                        );
                        return petDao.createPet(record, idToken);
                    })
                    .whenComplete((savedPet, err) -> Platform.runLater(() -> {
                        submit.setDisable(false);
                        uploadPhotoBtn.setDisable(false);
                        clearPhotoBtn.setDisable(false);

                        if (err != null) {
                            System.err.println("[AddPet] Failed to save pet: " + err.getMessage());
                            err.printStackTrace();
                            String msg = FirebaseAuthService.extractUserMessage(err);
                            status.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-fill:#B91C1C;");
                            status.setText("Could not save pet: " + msg);
                            showAlert(Alert.AlertType.ERROR, "Save Failed",
                                    "Could not save your pet to Firebase:\n\n" + msg);
                            return;
                        }

                        System.out.println("[AddPet] Pet saved successfully (" + savedPet.getPetId() + ")");
                        status.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-fill:#1e6b4f;");
                        status.setText("Pet added successfully!");

                        if (Home.instance != null) {
                            System.out.println("[AddPet] Refreshing My Pets list");
                            Home.instance.refreshMyPets();
                        }

                        inPetName.clear();
                        inBreed.clear();
                        inAge.clear();
                        inNextVaccinationDate.setValue(null);
                        resetPreview.run();

                        showAlert(Alert.AlertType.INFORMATION, "Success", "Pet added successfully!");
                    }));
        });

        // ---------- MODERN ROUNDED CARD CONTAINER ----------
        HBox row1 = new HBox(16, petNameField, breedField);
        HBox.setHgrow(petNameField, Priority.ALWAYS);
        HBox.setHgrow(breedField, Priority.ALWAYS);

        HBox row2 = new HBox(16, ageField, dateField);
        HBox.setHgrow(ageField, Priority.ALWAYS);
        HBox.setHgrow(dateField, Priority.ALWAYS);

        Text cardHeading = new Text("Pet Information");
        cardHeading.setStyle("-fx-font-size:16px;-fx-font-weight:bold;-fx-fill:#064E3B;");

        VBox formCard = new VBox(16, cardHeading, photoSection, row1, row2, submit, status);
        formCard.setPadding(new Insets(26));
        formCard.setMaxWidth(680);
        formCard.setStyle("-fx-background-color:white;-fx-border-color:#DCEAE5;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        formCard.setEffect(new DropShadow(16, 0, 4, Color.rgb(6, 78, 59, 0.08)));

        formCard.setOpacity(0);
        FadeTransition fade = new FadeTransition(Duration.millis(280), formCard);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);
        fade.play();

        VBox vb = new VBox(20, headerRow, formCard);
        vb.setPadding(new Insets(26));
        vb.setStyle("-fx-background-color:#F7FCFA;");

        ScrollPane sp = com.techyuva.view.Login.NavigationManager.wrapResponsiveScroll(vb, "#F7FCFA");
        Sidebar.makeVerticalScrollBarSlim(sp);

        HBox root = new HBox(0, Sidebar.create("Dashboard"), sp);
        HBox.setHgrow(sp, Priority.ALWAYS);

        return com.techyuva.view.Login.NavigationManager.createSizedScene(root);
    }

    /**
     * Reuses CloudinaryService when configured; falls back cleanly to persistent
     * application-local storage under ~/.jeevmitra/pets/{petId}.{ext}.
     */
    private CompletableFuture<String> persistPetPhoto(File photoFile, String petId) {
        if (photoFile == null) {
            return CompletableFuture.completedFuture("");
        }
        System.out.println("[AddPet] Uploading pet photo");
        return cloudinaryService.uploadImage(photoFile, "pets")
                .exceptionally(ex -> {
                    System.err.println("[AddPet] Cloudinary upload unavailable, using local storage: "
                            + ex.getMessage());
                    return copyPhotoToLocalStorage(photoFile, petId);
                });
    }

    private static String copyPhotoToLocalStorage(File source, String petId) {
        try {
            if (!Files.isReadable(source.toPath()) || Files.size(source.toPath()) <= 0) {
                throw new IOException("Selected photo file is empty or unreadable.");
            }
            Files.createDirectories(LOCAL_PET_PHOTO_DIR);
            String ext = extractExtension(source.getName());
            Path dest = LOCAL_PET_PHOTO_DIR.resolve(petId + "." + ext);
            Files.copy(source.toPath(), dest, StandardCopyOption.REPLACE_EXISTING);
            return dest.toUri().toString();
        } catch (IOException ex) {
            System.err.println("[AddPet] Failed to store local pet photo copy: " + ex.getMessage());
            ex.printStackTrace();
            throw new RuntimeException("Could not save pet photo to local storage.", ex);
        }
    }

    private static String extractExtension(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return "png";
        String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        return (ext.equals("jpg") || ext.equals("jpeg") || ext.equals("png")) ? ext : "png";
    }

    private static Image loadPlaceholderPaw() {
        var url = AddPetPage.class.getResource("/assets/icons/green/paw.png");
        if (url != null) {
            Image img = new Image(url.toExternalForm());
            if (!img.isError()) return img;
        }
        return Sidebar.loadImage("/assets/icons/green/paw.png");
    }

    private static void markInvalid(Control ctrl, String errorStyle, Text status, String msg) {
        ctrl.setStyle(errorStyle);
        ctrl.requestFocus();
        status.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-fill:#B91C1C;");
        status.setText(msg);
        showAlert(Alert.AlertType.WARNING, "Validation Error", msg);
    }

    private static void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private Text label(String value) {
        Text t = new Text(value);
        t.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-fill:#245B4B;");
        return t;
    }
}
