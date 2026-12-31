package com.techyuva.view.User;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.config.AiConfig;
import com.techyuva.controller.HealthScanController;
import com.techyuva.model.HealthReport;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.File;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * JeevMitra AI Health Scan page — preserves the existing green-and-white design
 * while performing REAL vision-based AI assessments (Gemini / OpenAI Vision)
 * using both the uploaded pet image and entered symptoms.
 *
 * Strictly zero fake, hardcoded, or randomly generated AI responses.
 */
public class HealthScanPage {

    private static final String SAFETY_DISCLAIMER =
            "This AI assessment is for preliminary guidance only and is not a substitute for examination by a qualified veterinarian.";
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a").withZone(ZoneId.systemDefault());

    private final HealthScanController controller = new HealthScanController();

    private File selectedImage;
    private HealthReport currentReport;
    private boolean currentReportSaved = false;

    public Scene getHealthScanScene(Runnable backtoHome) {

        // ================= PAGE HEADER =================

        Text title = new Text("AI Health Scan");
        title.setStyle("-fx-font-size:28px;-fx-font-weight:bold;-fx-fill:#064E3B;");

        Text subtitle = new Text(
            "Upload your pet's image and get a real AI-assisted preliminary health assessment"
        );
        subtitle.setStyle("-fx-font-size:13px;-fx-fill:#668078;");

        VBox titleText = new VBox(3, title, subtitle);
        HBox titleRow = new HBox(titleText);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        Button prevHeaderBtn = new Button("📋 View Previous Reports");
        prevHeaderBtn.setStyle(
            "-fx-background-color:white;-fx-text-fill:#176B50;-fx-font-weight:bold;" +
            "-fx-border-color:#D5E8E0;-fx-border-radius:8px;-fx-background-radius:8px;" +
            "-fx-padding:8px 14px;-fx-cursor:hand;"
        );
        prevHeaderBtn.setOnAction(e -> openPreviousReportsDialog(backtoHome));

        Region hdrSpacer = new Region();
        HBox.setHgrow(hdrSpacer, Priority.ALWAYS);
        HBox pageHeader = new HBox(16, titleRow, hdrSpacer, prevHeaderBtn);
        pageHeader.setAlignment(Pos.CENTER_LEFT);

        // ================= UPLOAD PET IMAGE CARD =================

        Text uploadTitle = new Text("▣  Upload Pet Image");
        uploadTitle.setStyle("-fx-font-size:20px;-fx-font-weight:bold;-fx-fill:#064E3B;");

        Label uploadBadge = new Label("Upload a clear image of your pet");
        uploadBadge.setStyle(
            "-fx-font-size:11px;-fx-text-fill:#286D59;" +
            "-fx-background-color:#EAF7F2;-fx-background-radius:16px;" +
            "-fx-padding:7px 10px;"
        );

        Region uploadHeaderSpacer = new Region();
        HBox.setHgrow(uploadHeaderSpacer, Priority.ALWAYS);
        HBox uploadHeader = new HBox(8, uploadTitle, uploadHeaderSpacer, uploadBadge);
        uploadHeader.setAlignment(Pos.CENTER_LEFT);

        Label uploadIcon = new Label("⇧");
        uploadIcon.setStyle("-fx-font-size:38px;-fx-text-fill:#238764;-fx-font-weight:bold;");

        Text uploadMessage = new Text("Choose an image of your pet");
        uploadMessage.setStyle("-fx-font-size:16px;-fx-font-weight:bold;-fx-fill:#174F3E;");

        Text uploadHint = new Text("Click below to browse • JPG, JPEG or PNG (max 10 MB)");
        uploadHint.setStyle("-fx-font-size:12px;-fx-fill:#668078;");

        ImageView imagePreview = new ImageView();
        imagePreview.setFitWidth(240);
        imagePreview.setFitHeight(155);
        imagePreview.setPreserveRatio(true);
        imagePreview.setSmooth(true);
        imagePreview.setVisible(false);
        imagePreview.setManaged(false);

        VBox emptyUploadContent = new VBox(6, uploadIcon, uploadMessage, uploadHint);
        emptyUploadContent.setAlignment(Pos.CENTER);

        Label uploadSuccess = new Label();
        uploadSuccess.setWrapText(true);
        uploadSuccess.setMaxWidth(Double.MAX_VALUE);
        uploadSuccess.setAlignment(Pos.CENTER_LEFT);
        uploadSuccess.setStyle(
            "-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:#16805D;" +
            "-fx-background-color:white;-fx-border-color:#DCEAE5;-fx-border-width:1px;" +
            "-fx-border-radius:10px;-fx-background-radius:10px;-fx-padding:9px 12px;"
        );
        uploadSuccess.setVisible(false);
        uploadSuccess.setManaged(false);

        VBox previewContent = new VBox(imagePreview);
        previewContent.setAlignment(Pos.CENTER);
        previewContent.setVisible(false);
        previewContent.setManaged(false);

        StackPane dropZone = new StackPane(emptyUploadContent, previewContent);
        dropZone.setMinHeight(180);
        dropZone.setPrefHeight(180);
        dropZone.setMaxHeight(180);
        dropZone.setMaxWidth(Double.MAX_VALUE);
        dropZone.setStyle(
            "-fx-background-color:#F2FBF7;-fx-border-color:#A8DCC7;" +
            "-fx-border-style:dashed;-fx-border-radius:12px;-fx-background-radius:12px;"
        );

        Button chooseImage = new Button("Choose Pet Image");
        chooseImage.setMaxWidth(Double.MAX_VALUE);
        chooseImage.setStyle(
            "-fx-background-color:#1E7658;-fx-text-fill:white;" +
            "-fx-font-size:13px;-fx-font-weight:bold;" +
            "-fx-background-radius:9px;-fx-padding:11px;-fx-cursor:hand;"
        );

        chooseImage.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Select Pet Image");
            chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Image Files", "*.png", "*.jpg", "*.jpeg")
            );
            File file = chooser.showOpenDialog(chooseImage.getScene().getWindow());
            if (file == null) return;
            try {
                Image image = new Image(file.toURI().toString(), 500, 400, true, true);
                if (image.isError()) throw new IllegalArgumentException("Invalid image");
                selectedImage = file;
                imagePreview.setImage(image);
                emptyUploadContent.setVisible(false);
                emptyUploadContent.setManaged(false);
                imagePreview.setVisible(true);
                imagePreview.setManaged(true);
                previewContent.setVisible(true);
                previewContent.setManaged(true);
                uploadSuccess.setText("✔ Image selected  •  " + file.getName());
                uploadSuccess.setVisible(true);
                uploadSuccess.setManaged(true);
            } catch (Exception ex) {
                showAlert(Alert.AlertType.ERROR, "Image Error",
                        "Unable to load this image. Please choose a valid JPG, JPEG, or PNG file.");
            }
        });

        VBox uploadCard = new VBox(12, uploadHeader, dropZone, chooseImage, uploadSuccess);
        uploadCard.setPadding(new Insets(16));
        uploadCard.setPrefWidth(430);
        uploadCard.setMinWidth(280);
        uploadCard.setMaxWidth(Double.MAX_VALUE);
        uploadCard.setStyle(cardStyle());
        HBox.setHgrow(uploadCard, Priority.ALWAYS);

        // ================= PET DETAILS CARD =================

        Text detailsTitle = new Text("▤  Pet Details");
        detailsTitle.setStyle("-fx-font-size:20px;-fx-font-weight:bold;-fx-fill:#064E3B;");

        Label lblPetName = createLabel("Pet Name *");
        TextField inPetName = new TextField();
        inPetName.setPromptText("Enter pet name");
        styleInput(inPetName);

        Label lblPetType = createLabel("Animal Type *");
        ComboBox<String> inPetType = new ComboBox<>();
        inPetType.getItems().addAll("Dog", "Cat", "Bird", "Rabbit", "Other");
        inPetType.setPromptText("Select animal type");
        inPetType.setMaxWidth(Double.MAX_VALUE);
        styleComboBox(inPetType);

        Label lblBreed = createLabel("Breed (optional)");
        TextField inBreed = new TextField();
        inBreed.setPromptText("Enter breed");
        styleInput(inBreed);

        Label lblAge = createLabel("Age *");
        TextField inAge = new TextField();
        inAge.setPromptText("e.g. 3");
        styleInput(inAge);

        Label lblAgeUnit = createLabel("Age Unit");
        ComboBox<String> ageUnit = new ComboBox<>();
        ageUnit.getItems().addAll("Months", "Years");
        ageUnit.setValue("Years");
        ageUnit.setMaxWidth(Double.MAX_VALUE);
        styleComboBox(ageUnit);

        Label lblSymptoms = createLabel("Symptoms (optional)");
        TextArea inSymptoms = new TextArea();
        inSymptoms.setPromptText("Describe symptoms, duration, appetite/behaviour changes, etc...");
        inSymptoms.setWrapText(true);
        inSymptoms.setPrefRowCount(3);
        inSymptoms.setMaxWidth(Double.MAX_VALUE);
        inSymptoms.setStyle(
            "-fx-font-size:13px;-fx-border-color:#DCEAE5;" +
            "-fx-border-radius:8px;-fx-background-radius:8px;"
        );

        VBox petNameBox = new VBox(5, lblPetName, inPetName);
        VBox petTypeBox = new VBox(5, lblPetType, inPetType);
        VBox breedBox = new VBox(5, lblBreed, inBreed);
        VBox ageBox = new VBox(5, lblAge, inAge);
        VBox ageUnitBox = new VBox(5, lblAgeUnit, ageUnit);

        HBox typeBreedRow = new HBox(12, petTypeBox, breedBox);
        HBox.setHgrow(petTypeBox, Priority.ALWAYS);
        HBox.setHgrow(breedBox, Priority.ALWAYS);
        HBox ageRow = new HBox(12, ageBox, ageUnitBox);
        HBox.setHgrow(ageBox, Priority.ALWAYS);
        HBox.setHgrow(ageUnitBox, Priority.ALWAYS);

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(20, 20);
        spinner.setVisible(false);
        spinner.setManaged(false);

        Label statusLabel = new Label("");
        statusLabel.setWrapText(true);
        statusLabel.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#16805D;");
        HBox statusRow = new HBox(8, spinner, statusLabel);
        statusRow.setAlignment(Pos.CENTER_LEFT);

        Button analyzeButton = new Button("✚   Analyze Pet Health");
        analyzeButton.setMaxWidth(Double.MAX_VALUE);
        analyzeButton.setStyle(
            "-fx-background-color:linear-gradient(to right,#18805D,#064E3B);" +
            "-fx-text-fill:white;-fx-font-size:15px;-fx-font-weight:bold;" +
            "-fx-background-radius:10px;-fx-padding:13px;-fx-cursor:hand;"
        );

        VBox detailsCard = new VBox(
            9, detailsTitle, petNameBox, typeBreedRow, ageRow,
            lblSymptoms, inSymptoms, analyzeButton, statusRow
        );
        detailsCard.setPadding(new Insets(16));
        detailsCard.setPrefWidth(460);
        detailsCard.setMinWidth(280);
        detailsCard.setMaxWidth(Double.MAX_VALUE);
        detailsCard.setStyle(cardStyle());
        HBox.setHgrow(detailsCard, Priority.ALWAYS);

        HBox topCards = new HBox(14, uploadCard, detailsCard);
        topCards.setAlignment(Pos.TOP_CENTER);

        // ================= RESULT CARD (3 MAIN CARDS PRESERVED) =================

        Text resultTitle = new Text("▤  AI Health Scan Result");
        resultTitle.setStyle("-fx-font-size:21px;-fx-font-weight:bold;-fx-fill:#064E3B;");

        Label timestampLabel = new Label("Waiting for real AI assessment");
        timestampLabel.setStyle("-fx-font-size:11.5px;-fx-text-fill:#668078;");

        Region resHdrSpacer = new Region();
        HBox.setHgrow(resHdrSpacer, Priority.ALWAYS);
        HBox resHeader = new HBox(10, resultTitle, resHdrSpacer, timestampLabel);
        resHeader.setAlignment(Pos.CENTER_LEFT);

        // Card 1: Primary Health Assessment
        ImageView resultPetImage = new ImageView();
        resultPetImage.setFitWidth(96);
        resultPetImage.setFitHeight(96);
        resultPetImage.setPreserveRatio(true);
        StackPane resultImageFrame = new StackPane(resultPetImage);
        resultImageFrame.setMinSize(96, 96);
        resultImageFrame.setPrefSize(96, 96);
        resultImageFrame.setStyle("-fx-background-color:#E8F5EF;-fx-background-radius:50px;");

        Label resultPetName = new Label("Your pet");
        resultPetName.setStyle("-fx-font-size:19px;-fx-font-weight:bold;-fx-text-fill:#064E3B;");

        Label resultPetInfo = new Label("Animal type  •  Breed  •  Age");
        resultPetInfo.setWrapText(true);
        resultPetInfo.setStyle("-fx-font-size:12px;-fx-text-fill:#668078;");

        Label riskBadge = new Label("●  Waiting for scan");
        riskBadge.setWrapText(true);
        riskBadge.setStyle(
            "-fx-font-size:11.5px;-fx-font-weight:bold;-fx-text-fill:#8A6D3B;" +
            "-fx-background-color:#FFF4D6;-fx-background-radius:16px;-fx-padding:7px 11px;"
        );

        Label healthSummary = new Label(
            "Upload a clear pet photo and enter details, then click Analyze Pet Health to run a real AI vision assessment."
        );
        healthSummary.setWrapText(true);
        healthSummary.setStyle(
            "-fx-font-size:12px;-fx-text-fill:#245B4B;" +
            "-fx-background-color:#EAF8F0;-fx-background-radius:10px;-fx-padding:11px;"
        );

        Label riskReasonLabel = new Label("");
        riskReasonLabel.setWrapText(true);
        riskReasonLabel.setStyle("-fx-font-size:11.5px;-fx-text-fill:#334155;");

        VBox petResultColumn = new VBox(
            9,
            new Label("Primary Health Assessment") {{
                setStyle("-fx-font-size:15px;-fx-font-weight:bold;-fx-text-fill:#064E3B;");
            }},
            resultImageFrame, resultPetName, resultPetInfo, riskBadge, riskReasonLabel, healthSummary
        );
        petResultColumn.setPadding(new Insets(14));
        petResultColumn.setMinWidth(245);
        petResultColumn.setStyle("-fx-background-color:#F2FBF6;-fx-background-radius:12px;"
                + "-fx-border-color:#D8EFE3;-fx-border-radius:12px;");
        HBox.setHgrow(petResultColumn, Priority.SOMETIMES);

        // Card 2: Possible Observations (Visible + Reported Symptoms clearly separated)
        Label observationsTitle = new Label("⌕  Possible Observations & Symptoms");
        observationsTitle.setStyle("-fx-font-size:15.5px;-fx-font-weight:bold;-fx-text-fill:#1456A0;");

        Label observationsText = new Label(
            "• Visible image observations (skin irritation, coat changes, wounds, eye discharge, swelling, etc.) "
            + "will appear here strictly from the connected AI vision model.\n\n"
            + "• Owner-reported symptoms and possible non-diagnostic explanations will be listed separately."
        );
        observationsText.setWrapText(true);
        observationsText.setStyle("-fx-font-size:12.5px;-fx-text-fill:#334155;");

        VBox observationsCard = new VBox(10, observationsTitle, observationsText);
        observationsCard.setPadding(new Insets(15));
        observationsCard.setMinWidth(230);
        observationsCard.setStyle(
            "-fx-background-color:#EFF7FF;-fx-background-radius:12px;" +
            "-fx-border-color:#D8EAFB;-fx-border-radius:12px;"
        );
        HBox.setHgrow(observationsCard, Priority.ALWAYS);

        // Card 3: Recommendations & Next Steps
        Label recommendationsTitle = new Label("✦  Recommendations & Next Steps");
        recommendationsTitle.setStyle("-fx-font-size:15.5px;-fx-font-weight:bold;-fx-text-fill:#7A4B00;");

        Label recommendationsText = new Label(
            "✓  General care, hygiene, food & water suggestions will appear after analysis.\n\n"
            + "✓  Warning signs and when to consult a veterinarian will be highlighted.\n\n"
            + "✓  No medicines or dosages are ever prescribed."
        );
        recommendationsText.setWrapText(true);
        recommendationsText.setStyle("-fx-font-size:12.5px;-fx-text-fill:#334155;");

        VBox recommendationsCard = new VBox(10, recommendationsTitle, recommendationsText);
        recommendationsCard.setPadding(new Insets(15));
        recommendationsCard.setMinWidth(230);
        recommendationsCard.setStyle(
            "-fx-background-color:#FFFAEB;-fx-background-radius:12px;" +
            "-fx-border-color:#F7E9BE;-fx-border-radius:12px;"
        );
        HBox.setHgrow(recommendationsCard, Priority.ALWAYS);

        HBox resultColumns = new HBox(14, petResultColumn, observationsCard, recommendationsCard);
        resultColumns.setAlignment(Pos.TOP_LEFT);

        // Mandatory Veterinary Safety Disclaimer
        Label disclaimerLabel = new Label("⚠  " + SAFETY_DISCLAIMER);
        disclaimerLabel.setWrapText(true);
        disclaimerLabel.setMaxWidth(Double.MAX_VALUE);
        disclaimerLabel.setStyle(
            "-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#7C2D12;" +
            "-fx-background-color:#FFEDD5;-fx-border-color:#FDBA74;" +
            "-fx-border-radius:8px;-fx-background-radius:8px;-fx-padding:10px 12px;"
        );

        // Action Buttons
        Button saveReportBtn = new Button("💾  Save Health Report");
        saveReportBtn.setDisable(true);
        saveReportBtn.setStyle(primaryBtnStyle());

        Button bookVetBtn = new Button("🩺  Book Veterinarian Appointment");
        bookVetBtn.setStyle(outlineBtnStyle());

        Button scanAnotherBtn = new Button("↻  Scan Another Pet");
        scanAnotherBtn.setStyle(outlineBtnStyle());

        Button viewPrevBtn = new Button("📋  View Previous Reports");
        viewPrevBtn.setStyle(outlineBtnStyle());

        HBox resultActions = new HBox(10, saveReportBtn, bookVetBtn, scanAnotherBtn, viewPrevBtn);
        resultActions.setAlignment(Pos.CENTER_LEFT);

        VBox resultCard = new VBox(14, resHeader, new Separator(), resultColumns, disclaimerLabel, resultActions);
        resultCard.setPadding(new Insets(18));
        resultCard.setMaxWidth(Double.MAX_VALUE);
        resultCard.setStyle(cardStyle());

        // ================= ANALYZE ACTION (REAL AI VISION API) =================

        analyzeButton.setOnAction(e -> {
            String petName = inPetName.getText().trim();
            String petType = inPetType.getValue();
            String breed = inBreed.getText().trim();
            String ageText = inAge.getText().trim();
            String unit = ageUnit.getValue() == null ? "Years" : ageUnit.getValue();
            String symptoms = inSymptoms.getText().trim();

            String validationErr = HealthScanController.validateScanInput(
                    selectedImage, petName, petType, ageText, true);
            if (validationErr != null) {
                showAlert(Alert.AlertType.WARNING, "Validation Required", validationErr);
                return;
            }

            if (!AiConfig.isConfigured()) {
                showAlert(Alert.AlertType.INFORMATION, "AI Provider Not Configured",
                        AiConfig.buildMissingConfigMessage());
                statusLabel.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#B45309;");
                statusLabel.setText("AI provider not configured — no fake assessment generated.");
                return;
            }

            analyzeButton.setDisable(true);
            saveReportBtn.setDisable(true);
            spinner.setVisible(true);
            spinner.setManaged(true);
            statusLabel.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#16805D;");
            statusLabel.setText("Analyzing image and symptoms with " + AiConfig.getProviderDisplayLabel() + "...");

            controller.analyzePet(selectedImage, petName, petType, breed, ageText, unit, symptoms)
                    .whenComplete((report, ex) -> Platform.runLater(() -> {
                        analyzeButton.setDisable(false);
                        spinner.setVisible(false);
                        spinner.setManaged(false);
                        if (ex != null) {
                            statusLabel.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#B91C1C;");
                            statusLabel.setText("Analysis failed — please review the message.");
                            showAlert(Alert.AlertType.ERROR, "AI Health Analysis Failed",
                                    FirebaseAuthService.extractUserMessage(ex));
                            return;
                        }

                        currentReport = report;
                        currentReportSaved = false;
                        saveReportBtn.setDisable(false);
                        saveReportBtn.setText("💾  Save Health Report");

                        if (selectedImage != null) {
                            resultPetImage.setImage(new Image(selectedImage.toURI().toString(), 160, 160, true, true));
                        }
                        resultPetName.setText(report.getPetName());
                        resultPetInfo.setText(report.getAnimalType()
                                + (report.getBreed().isBlank() ? "" : " • " + report.getBreed())
                                + " • " + report.getAge());

                        String[] badgeColors = HealthReport.riskBadgeColors(report.getRiskLevel());
                        riskBadge.setText("●  " + report.getRiskDisplayText());
                        riskBadge.setStyle("-fx-font-size:11.5px;-fx-font-weight:bold;"
                                + "-fx-background-color:" + badgeColors[0] + ";"
                                + "-fx-text-fill:" + badgeColors[1] + ";"
                                + "-fx-background-radius:16px;-fx-padding:7px 11px;");

                        riskReasonLabel.setText(report.getRiskExplanation().isBlank()
                                ? "" : "Reason: " + report.getRiskExplanation());

                        String summaryBody = report.getPrimaryAssessment();
                        if (!report.getGeneralObservation().isBlank()) {
                            summaryBody += "\n\nGeneral Observation:\n" + report.getGeneralObservation();
                        }
                        if (!report.getAssessmentStatus().isBlank()) {
                            summaryBody += "\n\nStatus: " + report.getAssessmentStatus();
                        }
                        healthSummary.setText(summaryBody);

                        String obsBody = "VISIBLE IMAGE OBSERVATIONS:\n"
                                + (report.getVisibleObservations().isBlank() ? "None clearly visible." : report.getVisibleObservations())
                                + "\n\nOWNER-REPORTED SYMPTOMS:\n"
                                + (report.getReportedSymptoms().isBlank() ? "None entered." : report.getReportedSymptoms())
                                + "\n\nPOSSIBLE EXPLANATIONS (Non-Diagnostic):\n"
                                + (report.getPossibleExplanations().isBlank() ? "Insufficient details." : report.getPossibleExplanations())
                                + "\n\nVeterinary Attention Advised: " + (report.isRequiresVetAttention() ? "Yes" : "Monitor closely");
                        observationsText.setText(obsBody);

                        String recBody = (report.getRecommendations().isBlank()
                                ? "Consult a veterinarian for personalized advice." : report.getRecommendations());
                        if (!report.getWarningSigns().isBlank()) {
                            recBody += "\n\n⚠ WARNING SIGNS (Seek immediate vet care):\n" + report.getWarningSigns();
                        }
                        recommendationsText.setText(recBody);

                        timestampLabel.setText("Assessed " + formatDate(report.getCreatedAt())
                                + "  •  " + report.getAiProvider());
                        statusLabel.setText("AI preliminary assessment complete.");
                    }));
        });

        // ================= RESULT ACTION HANDLERS =================

        saveReportBtn.setOnAction(e -> {
            if (currentReport == null || currentReportSaved) return;
            saveReportBtn.setDisable(true);
            saveReportBtn.setText("Saving to Firebase...");
            controller.saveHealthReport(currentReport, selectedImage)
                    .whenComplete((saved, ex) -> Platform.runLater(() -> {
                        if (ex != null) {
                            saveReportBtn.setDisable(false);
                            saveReportBtn.setText("💾  Save Health Report");
                            showAlert(Alert.AlertType.ERROR, "Save Failed",
                                    FirebaseAuthService.extractUserMessage(ex));
                            return;
                        }
                        currentReportSaved = true;
                        saveReportBtn.setText("✔  Saved (" + saved.getReportId() + ")");
                        showAlert(Alert.AlertType.INFORMATION, "Report Saved",
                                "Health report " + saved.getReportId() + " has been saved to your Firebase medical_reports history.");
                    }));
        });

        bookVetBtn.setOnAction(e -> {
            String pn = currentReport != null ? currentReport.getPetName() : inPetName.getText().trim();
            String at = currentReport != null ? currentReport.getAnimalType() : inPetType.getValue();
            String br = currentReport != null ? currentReport.getBreed() : inBreed.getText().trim();
            String ag = inAge.getText().trim();
            String au = ageUnit.getValue() == null ? "Years" : ageUnit.getValue();
            String notes = currentReport != null
                    ? currentReport.buildAppointmentNotes()
                    : inSymptoms.getText().trim();
            Home.primaryStage.setScene(new AppointmentPage().getAppointmentScene(
                    backtoHome, pn, at, br, ag, au, "Illness / Injury", notes));
        });

        scanAnotherBtn.setOnAction(e -> {
            selectedImage = null;
            currentReport = null;
            currentReportSaved = false;
            inPetName.clear();
            inPetType.getSelectionModel().clearSelection();
            inBreed.clear();
            inAge.clear();
            ageUnit.setValue("Years");
            inSymptoms.clear();
            imagePreview.setImage(null);
            imagePreview.setVisible(false);
            imagePreview.setManaged(false);
            previewContent.setVisible(false);
            previewContent.setManaged(false);
            emptyUploadContent.setVisible(true);
            emptyUploadContent.setManaged(true);
            uploadSuccess.setVisible(false);
            uploadSuccess.setManaged(false);
            saveReportBtn.setDisable(true);
            saveReportBtn.setText("💾  Save Health Report");
            resultPetImage.setImage(null);
            resultPetName.setText("Your pet");
            resultPetInfo.setText("Animal type  •  Breed  •  Age");
            riskBadge.setText("●  Waiting for scan");
            riskBadge.setStyle("-fx-font-size:11.5px;-fx-font-weight:bold;-fx-text-fill:#8A6D3B;"
                    + "-fx-background-color:#FFF4D6;-fx-background-radius:16px;-fx-padding:7px 11px;");
            riskReasonLabel.setText("");
            healthSummary.setText("Upload a clear pet photo and enter details, then click Analyze Pet Health.");
            observationsText.setText("Observations will appear here after real AI analysis.");
            recommendationsText.setText("Recommendations will appear here after real AI analysis.");
            timestampLabel.setText("Waiting for real AI assessment");
            statusLabel.setText("");
        });

        viewPrevBtn.setOnAction(e -> openPreviousReportsDialog(backtoHome));

        // ================= MAIN PAGE / STATIC SIDEBAR =================

        VBox content = new VBox(14, pageHeader, topCards, resultCard);
        content.setPadding(new Insets(16));
        content.setFillWidth(true);
        content.setStyle("-fx-background-color:#F1F8F5;");

        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.setFitToWidth(true);
        scrollPane.setPannable(true);
        scrollPane.setStyle("-fx-background:#F1F8F5;-fx-background-color:#F1F8F5;");

        HBox root = new HBox(0, Sidebar.create("AI Health Scan"), scrollPane);
        HBox.setHgrow(scrollPane, Priority.ALWAYS);

        return com.techyuva.view.Login.NavigationManager.createSizedScene(root);
    }

    private void openPreviousReportsDialog(Runnable backtoHome) {
        Stage modal = new Stage();
        modal.initModality(Modality.APPLICATION_MODAL);
        modal.setTitle("Previous AI Health Scan Reports");

        VBox listBox = new VBox(10);
        listBox.setPadding(new Insets(14));
        Label loading = new Label("Loading your saved health reports from Firebase...");
        listBox.getChildren().add(loading);

        controller.loadPreviousReports().whenComplete((reports, ex) -> Platform.runLater(() -> {
            listBox.getChildren().clear();
            if (ex != null) {
                Label err = new Label("Could not load reports: " + FirebaseAuthService.extractUserMessage(ex));
                err.setStyle("-fx-text-fill:#B91C1C;-fx-font-weight:bold;");
                err.setWrapText(true);
                listBox.getChildren().add(err);
                return;
            }
            if (reports.isEmpty()) {
                listBox.getChildren().add(new Label("No saved AI health scan reports yet."));
                return;
            }
            for (HealthReport r : reports) {
                ImageView iv = new ImageView();
                iv.setFitWidth(72);
                iv.setFitHeight(72);
                iv.setPreserveRatio(true);
                if (r.getImageUrl() != null && r.getImageUrl().startsWith("https://")) {
                    iv.setImage(new Image(r.getImageUrl(), 120, 120, true, true, true));
                }
                String[] colors = HealthReport.riskBadgeColors(r.getRiskLevel());
                Label badge = new Label(r.getRiskLevel());
                badge.setStyle("-fx-background-color:" + colors[0] + ";-fx-text-fill:" + colors[1]
                        + ";-fx-font-weight:bold;-fx-font-size:11px;-fx-padding:4 9;-fx-background-radius:10;");
                Label head = new Label(r.getPetName() + " (" + r.getAnimalType() + ")  •  " + r.getReportId());
                head.setStyle("-fx-font-size:14px;-fx-font-weight:bold;-fx-text-fill:#064E3B;");
                Label meta = new Label(formatDate(r.getCreatedAt()) + "  •  " + r.getAiProvider());
                meta.setStyle("-fx-font-size:11px;-fx-text-fill:#64748B;");
                Label sum = new Label(r.getPrimaryAssessment());
                sum.setWrapText(true);

                Button viewBtn = new Button("Open Report");
                viewBtn.setStyle(outlineBtnStyle());
                viewBtn.setOnAction(e -> showAlert(Alert.AlertType.INFORMATION,
                        r.getReportId() + " — " + r.getPetName(),
                        "Date: " + formatDate(r.getCreatedAt())
                        + "\nRisk Level: " + r.getRiskDisplayText()
                        + "\n\nSummary:\n" + r.getPrimaryAssessment()
                        + "\n\nVisible Observations:\n" + r.getVisibleObservations()
                        + "\n\nReported Symptoms:\n" + r.getReportedSymptoms()
                        + "\n\nPossible Explanations:\n" + r.getPossibleExplanations()
                        + "\n\nRecommendations:\n" + r.getRecommendations()
                        + "\n\n" + SAFETY_DISCLAIMER));

                Button bookBtn = new Button("Book Vet Appointment");
                bookBtn.setStyle(primaryBtnStyle());
                bookBtn.setOnAction(e -> {
                    modal.close();
                    String ageRaw = r.getAge() == null ? "" : r.getAge().trim();
                    String[] parts = ageRaw.split("\\s+", 2);
                    String parsedAge = parts.length > 0 ? parts[0] : "";
                    String parsedUnit = (parts.length > 1 && parts[1].toLowerCase().startsWith("m"))
                            ? "Months" : "Years";
                    Home.primaryStage.setScene(new AppointmentPage().getAppointmentScene(
                            backtoHome, r.getPetName(), r.getAnimalType(), r.getBreed(),
                            parsedAge, parsedUnit, "Illness / Injury", r.buildAppointmentNotes()));
                });

                VBox info = new VBox(5, head, meta, sum, new HBox(8, badge, viewBtn, bookBtn));
                HBox.setHgrow(info, Priority.ALWAYS);
                HBox row = new HBox(12, iv, info);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(12));
                row.setStyle("-fx-background-color:white;-fx-border-color:#DCEAE5;"
                        + "-fx-border-radius:10;-fx-background-radius:10;");
                listBox.getChildren().add(row);
            }
        }));

        ScrollPane sp = new ScrollPane(listBox);
        sp.setFitToWidth(true);
        sp.setStyle("-fx-background:#F1F8F5;-fx-background-color:#F1F8F5;");
        modal.setScene(new Scene(sp, 760, 520));
        modal.showAndWait();
    }

    public String cardStyle() {
        return "-fx-background-color:white;-fx-border-color:#E0ECE7;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;";
    }

    public Label createLabel(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:#245B4B;");
        return label;
    }

    public void styleInput(TextField field) {
        field.setMaxWidth(Double.MAX_VALUE);
        field.setPrefHeight(42);
        field.setStyle("-fx-font-size:13px;-fx-background-color:white;"
                + "-fx-border-color:#DCEAE5;-fx-border-radius:8px;-fx-background-radius:8px;-fx-padding:10px;");
    }

    public void styleComboBox(ComboBox<String> combo) {
        combo.setPrefHeight(42);
        combo.setStyle("-fx-font-size:13px;-fx-background-color:white;"
                + "-fx-border-color:#DCEAE5;-fx-border-radius:8px;-fx-background-radius:8px;");
    }

    private String primaryBtnStyle() {
        return "-fx-background-color:#087653;-fx-text-fill:white;-fx-font-weight:bold;"
                + "-fx-font-size:12.5px;-fx-background-radius:8px;-fx-padding:9px 14px;-fx-cursor:hand;";
    }

    private String outlineBtnStyle() {
        return "-fx-background-color:white;-fx-text-fill:#176B50;-fx-font-weight:bold;"
                + "-fx-font-size:12.5px;-fx-border-color:#D5E8E0;-fx-border-radius:8px;"
                + "-fx-background-radius:8px;-fx-padding:9px 14px;-fx-cursor:hand;";
    }

    private static String formatDate(String iso) {
        if (iso == null || iso.isBlank()) return "—";
        try { return DATE_FMT.format(Instant.parse(iso)); }
        catch (Exception ignored) { return iso.length() >= 10 ? iso.substring(0, 10) : iso; }
    }

    private void showAlert(Alert.AlertType type, String heading, String message) {
        Alert alert = new Alert(type);
        alert.setTitle("JeevMitra - AI Health Scan");
        alert.setHeaderText(heading);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
