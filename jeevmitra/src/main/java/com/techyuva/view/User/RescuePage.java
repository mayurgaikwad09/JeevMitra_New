package com.techyuva.view.User;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.controller.rescuecontroller.RescueReportController;
import com.techyuva.model.rescuemodel.RescueReport;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class RescuePage {

    private static final String GREEN = "#145A43";
    private static final String DARK_GREEN = "#0B3D2C";
    private static final String BG = "#F5FAF7";
    private static final String BORDER = "#D9E9E0";
    private static final String TEXT = "#21483A";

    private final RescueReportController controller = new RescueReportController();

    private VBox myReportsCardsBox;
    private ScrollPane myReportsScroll;
    private final Label myReportsStatus = new Label("Loading your rescue reports...");
    private final Label myReportsNotifBanner = new Label("");
    private final Map<String, String> lastKnownStatuses = new HashMap<>();
    private String pendingSelectReportId;

    public Scene getRescueScene(Runnable backToHome) {
        return getRescueScene(backToHome, null);
    }

    /**
     * Opens Report Rescue directly on the My Rescue Reports view.
     * When selectReportId is provided, highlights and scrolls to that report card.
     */
    public Scene getRescueScene(Runnable backToHome, String selectReportId) {
        this.pendingSelectReportId = selectReportId;

        // ---------- Header ----------
        Text title = new Text("Report Rescue");
        title.setFont(Font.font("System", FontWeight.BOLD, 27));
        title.setFill(Color.web(DARK_GREEN));
        Label subtitle = new Label("Track your submitted animal rescue reports and live status updates.");
        subtitle.setWrapText(true);
        subtitle.setStyle("-fx-font-size:13px;-fx-text-fill:#688177;");
        VBox titleBox = new VBox(4, title, subtitle);
        HBox header = new HBox(titleBox);
        header.setAlignment(Pos.CENTER_LEFT);

        // ---------- Default & Only Content: My Rescue Reports ----------
        VBox myReportsContent = buildMyReportsTab();
        VBox.setVgrow(myReportsContent, Priority.ALWAYS);

        VBox mainArea = new VBox(14, header, myReportsContent);
        mainArea.setPadding(new Insets(20));
        mainArea.setStyle("-fx-background-color:" + BG + ";");
        HBox.setHgrow(mainArea, Priority.ALWAYS);

        VBox sidebar = Sidebar.create("Report Rescue");

        HBox root = new HBox(0, sidebar, mainArea);
        root.setStyle("-fx-background-color:" + BG + ";");

        Scene scene = com.techyuva.view.Login.NavigationManager.createSizedScene(root);
        root.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene == null) {
                controller.stopAutoRefresh();
            }
        });

        refreshMyReports();
        controller.startAutoRefresh(45, this::refreshMyReports);
        return scene;
    }

    private VBox buildMyReportsTab() {
        Button refreshBtn = new Button("Refresh Status");
        refreshBtn.setStyle(buttonStyle(true));
        refreshBtn.setOnAction(e -> refreshMyReports());

        myReportsStatus.setStyle("-fx-font-size:12.5px;-fx-font-weight:bold;-fx-text-fill:#688177;");
        HBox toolbar = new HBox(12, refreshBtn, myReportsStatus);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        myReportsNotifBanner.setStyle(
                "-fx-background-color:#DBEAFE;-fx-text-fill:#1E40AF;-fx-font-weight:bold;"
                        + "-fx-font-size:12.5px;-fx-padding:8px 14px;-fx-background-radius:8px;");
        myReportsNotifBanner.setVisible(false);
        myReportsNotifBanner.setManaged(false);
        myReportsNotifBanner.setMaxWidth(Double.MAX_VALUE);

        myReportsCardsBox = new VBox(12);
        myReportsCardsBox.setPadding(new Insets(4, 2, 12, 2));

        myReportsScroll = new ScrollPane(myReportsCardsBox);
        myReportsScroll.setFitToWidth(true);
        myReportsScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        myReportsScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        myReportsScroll.setStyle("-fx-background:transparent;-fx-background-color:transparent;-fx-padding:0;");
        Sidebar.makeVerticalScrollBarSlim(myReportsScroll);
        VBox.setVgrow(myReportsScroll, Priority.ALWAYS);

        VBox wrapper = new VBox(12, toolbar, myReportsNotifBanner, myReportsScroll);
        wrapper.setPadding(new Insets(8, 0, 0, 0));
        VBox.setVgrow(wrapper, Priority.ALWAYS);
        return wrapper;
    }

    private void refreshMyReports() {
        if (!SessionManager.getInstance().isAuthenticated()) {
            Platform.runLater(() -> {
                myReportsStatus.setText("Sign in to view your rescue reports.");
                renderEmptyReportsState();
            });
            return;
        }
        controller.loadMyReports()
                .whenComplete((list, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        myReportsStatus.setText("Error: " + FirebaseAuthService.extractUserMessage(error));
                        return;
                    }

                    // Detect live status updates from Admin / Rescue Team
                    List<String> changes = new ArrayList<>();
                    for (RescueReport r : list) {
                        String prev = lastKnownStatuses.put(r.getReportId(), r.getStatus());
                        if (prev != null && !prev.equals(r.getStatus())) {
                            changes.add(r.getReportId() + " → " + RescueReport.displayStatus(r.getStatus()));
                        }
                    }
                    if (!changes.isEmpty()) {
                        myReportsNotifBanner.setText("🔔 Status updated: " + String.join("  •  ", changes));
                        myReportsNotifBanner.setVisible(true);
                        myReportsNotifBanner.setManaged(true);
                    }

                    myReportsStatus.setText("Showing " + list.size() + " report(s) — auto-syncing every 6s.");
                    renderReportCards(list);
                }));
    }

    private void renderEmptyReportsState() {
        if (myReportsCardsBox == null) return;
        myReportsCardsBox.getChildren().clear();
        VBox empty = new VBox(6);
        empty.setAlignment(Pos.CENTER);
        empty.setPadding(new Insets(48, 20, 48, 20));
        empty.setStyle(cardStyle());
        Label icon = new Label("🐾");
        icon.setStyle("-fx-font-size:32px;");
        Label title = new Label("No rescue reports yet.");
        title.setStyle("-fx-font-size:17px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");
        Label sub = new Label("Your submitted animal rescue reports will appear here.");
        sub.setStyle("-fx-font-size:13px;-fx-text-fill:#688177;");
        empty.getChildren().addAll(icon, title, sub);
        myReportsCardsBox.getChildren().add(empty);
    }

    private void renderReportCards(List<RescueReport> list) {
        if (myReportsCardsBox == null) return;
        if (list == null || list.isEmpty()) {
            renderEmptyReportsState();
            return;
        }
        myReportsCardsBox.getChildren().clear();

        Node scrollTarget = null;
        for (RescueReport r : list) {
            boolean highlight = pendingSelectReportId != null
                    && !pendingSelectReportId.isBlank()
                    && pendingSelectReportId.trim().equalsIgnoreCase(r.getReportId());
            HBox card = createUserReportCard(r, highlight);
            myReportsCardsBox.getChildren().add(card);
            if (highlight) {
                scrollTarget = card;
            }
        }
        if (scrollTarget != null && myReportsScroll != null) {
            final Node target = scrollTarget;
            pendingSelectReportId = null;
            Platform.runLater(() -> {
                double totalH = myReportsCardsBox.getBoundsInLocal().getHeight();
                double nodeY = target.getBoundsInParent().getMinY();
                double viewH = myReportsScroll.getViewportBounds().getHeight();
                double maxScroll = Math.max(1.0, totalH - viewH);
                myReportsScroll.setVvalue(Math.max(0.0, Math.min(1.0, (nodeY - 20.0) / maxScroll)));
            });
        }
    }

    private HBox createUserReportCard(RescueReport r, boolean highlighted) {
        StackPane photoWrap = new StackPane();
        photoWrap.setPrefSize(120, 96);
        photoWrap.setMinSize(120, 96);
        photoWrap.setMaxSize(120, 96);
        photoWrap.setStyle("-fx-background-color:#F0F7F3;-fx-background-radius:10px;-fx-cursor:hand;");
        if (r.getPhotoPath() != null && !r.getPhotoPath().isBlank()) {
            ImageView iv = new ImageView(new Image(r.getPhotoPath(), 120, 96, false, true, true));
            iv.setFitWidth(120);
            iv.setFitHeight(96);
            iv.setPreserveRatio(true);
            photoWrap.getChildren().add(iv);
            photoWrap.setOnMouseClicked(e -> showPhotoDialog(r));
        } else {
            photoWrap.getChildren().add(new Label("No photo"));
        }

        Label idLbl = new Label(safe(r.getReportId()));
        idLbl.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#688177;");

        Label injuryLbl = new Label(safe(r.getInjuryType()));
        injuryLbl.setStyle("-fx-font-size:16px;-fx-font-weight:bold;-fx-text-fill:" + DARK_GREEN + ";");

        Label badge = createStatusBadge(r.getStatus());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox topRow = new HBox(10, injuryLbl, idLbl, spacer, badge);
        topRow.setAlignment(Pos.CENTER_LEFT);

        String locText = "📍 " + safe(r.getLocation());
        if (r.hasCoordinates()) {
            locText += String.format("  (%.4f, %.4f)", r.getLatitude(), r.getLongitude());
        }
        Label locLbl = new Label(locText);
        locLbl.setStyle("-fx-font-size:12.5px;-fx-text-fill:" + TEXT + ";");
        locLbl.setWrapText(true);

        Label descLbl = new Label(safe(r.getDescription()));
        descLbl.setStyle("-fx-font-size:12.5px;-fx-text-fill:#506B5F;");
        descLbl.setWrapText(true);

        Label dateLbl = new Label("Submitted: " + formatDateTime(r.getCreatedAt())
                + (r.getUpdatedAt() != null && !r.getUpdatedAt().isBlank()
                ? "   •   Updated: " + formatDateTime(r.getUpdatedAt()) : ""));
        dateLbl.setStyle("-fx-font-size:11px;-fx-text-fill:#688177;");

        VBox details = new VBox(5, topRow, locLbl, descLbl, dateLbl);
        HBox.setHgrow(details, Priority.ALWAYS);

        HBox card = new HBox(16, photoWrap, details);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setPadding(new Insets(14));
        card.setStyle(highlighted
                ? "-fx-background-color:#E7F6EE;-fx-background-radius:14px;-fx-border-color:#145A43;-fx-border-width:2px;-fx-border-radius:14px;"
                : cardStyle());
        return card;
    }

    private void showPhotoDialog(RescueReport r) {
        Alert dialog = new Alert(Alert.AlertType.INFORMATION);
        dialog.setTitle("Rescue Report Photo");
        dialog.setHeaderText(safe(r.getInjuryType()) + " — " + safe(r.getReportId()));
        ImageView fullImg = new ImageView(new Image(r.getPhotoPath(), 420, 320, true, true, true));
        fullImg.setFitWidth(420);
        fullImg.setFitHeight(320);
        fullImg.setPreserveRatio(true);
        dialog.getDialogPane().setContent(new VBox(10, fullImg, new Label(safe(r.getLocation()))));
        dialog.showAndWait();
    }

    public static Label createStatusBadge(String rawStatus) {
        String status = RescueReport.normalizeStatus(rawStatus);
        String label = RescueReport.displayStatus(status);
        String bg;
        String fg;
        switch (status) {
            case RescueReport.STATUS_DISPATCHED, RescueReport.STATUS_IN_PROGRESS -> {
                bg = "#DBEAFE";
                fg = "#1D4ED8";
            }
            case RescueReport.STATUS_RESCUED -> {
                bg = "#DCFCE7";
                fg = "#15803D";
            }
            case RescueReport.STATUS_ACCEPTED -> {
                bg = "#CCFBF1";
                fg = "#0F766E";
            }
            case RescueReport.STATUS_REJECTED -> {
                bg = "#FEE2E2";
                fg = "#B91C1C";
            }
            default -> { // PENDING = Yellow
                bg = "#FEF3C7";
                fg = "#B45309";
            }
        }
        Label badge = new Label(label);
        badge.setStyle("-fx-background-color:" + bg + ";-fx-text-fill:" + fg
                + ";-fx-font-weight:bold;-fx-font-size:11.5px;-fx-padding:4px 11px;-fx-background-radius:12px;");
        return badge;
    }

    private static String formatDateTime(String iso) {
        if (iso == null || iso.isBlank()) return "-";
        String cleaned = iso.replace('T', ' ');
        return cleaned.length() >= 16 ? cleaned.substring(0, 16) : cleaned;
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private String buttonStyle(boolean primary) {
        if (primary) {
            return "-fx-background-color:" + GREEN + ";-fx-text-fill:white;-fx-font-size:14px;-fx-font-weight:bold;"
                    + "-fx-background-radius:10px;-fx-cursor:hand;-fx-padding:11px 18px;"
                    + "-fx-effect:dropshadow(gaussian,rgba(8,118,83,0.28),10,0.2,0,3);";
        }
        return "-fx-background-color:white;-fx-text-fill:" + GREEN + ";-fx-font-size:13.5px;-fx-font-weight:bold;"
                + "-fx-border-color:" + BORDER + ";-fx-border-width:1.2px;-fx-border-radius:10px;"
                + "-fx-background-radius:10px;-fx-cursor:hand;-fx-padding:11px 18px;";
    }

    private String cardStyle() {
        return "-fx-background-color:white;-fx-background-radius:16px;"
                + "-fx-border-color:" + BORDER + ";-fx-border-radius:16px;";
    }
}
