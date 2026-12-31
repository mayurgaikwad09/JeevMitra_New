package com.techyuva.view.Doctor;

import com.techyuva.model.Appointment;
import com.techyuva.model.MedicalRecord;

import java.io.File;
import java.util.List;
import java.util.function.Consumer;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;

/**
 * Main Veterinarian Dashboard home view preserving the original JeevMitra design
 * (green theme, translucent rounded cards, hover shadows, two-column layout).
 *
 * Refactored: all video consultation widgets, call controls, and call banners have been
 * moved cleanly to the dedicated "Video Calls" sidebar tab (VideoConsultationsPage).
 */
public class DoctorDashboard {

    private Node image(String path, double width, double height) {
        try {
            File file = new File(path);
            if (file.exists()) {
                ImageView view = new ImageView(new Image(file.toURI().toString()));
                view.setFitWidth(width);
                view.setFitHeight(height);
                view.setPreserveRatio(true);
                return view;
            }
            var res = getClass().getResource(path.startsWith("/") ? path : "/assets/images/" + new File(path).getName());
            if (res != null) {
                ImageView view = new ImageView(new Image(res.toExternalForm()));
                view.setFitWidth(width);
                view.setFitHeight(height);
                view.setPreserveRatio(true);
                return view;
            }
        } catch (Exception ignored) { }
        return new Region();
    }

    private Text text(String value, int size, boolean bold, String color) {
        Text t = new Text(value);
        t.setStyle("-fx-font-size:" + size + "px;" + (bold ? "-fx-font-weight:bold;" : ""));
        t.setFill(Color.web(color));
        return t;
    }

    private Button actionButton(String label, Runnable action) {
        Button button = new Button(label);
        String normal = "-fx-background-color:#16815F;-fx-text-fill:white;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-padding:9px 16px;-fx-background-radius:10px;-fx-cursor:hand;";
        String hover = "-fx-background-color:#10543F;-fx-text-fill:white;-fx-font-size:13px;"
                + "-fx-font-weight:bold;-fx-padding:9px 16px;-fx-background-radius:10px;-fx-cursor:hand;"
                + "-fx-effect:dropshadow(gaussian,rgba(16,84,63,0.28),14,0.25,0,4);";
        button.setStyle(normal);
        button.setOnMouseEntered(e -> button.setStyle(hover));
        button.setOnMouseExited(e -> button.setStyle(normal));
        button.setOnAction(e -> action.run());
        return button;
    }

    private void addCardHover(Region card) {
        DropShadow normalShadow = new DropShadow(12, 0, 3, Color.rgb(16, 84, 63, 0.08));
        DropShadow hoverShadow = new DropShadow(20, 0, 6, Color.rgb(16, 84, 63, 0.18));
        card.setEffect(normalShadow);
        card.setOnMouseEntered(e -> { card.setEffect(hoverShadow); card.setTranslateY(-2); });
        card.setOnMouseExited(e -> { card.setEffect(normalShadow); card.setTranslateY(0); });
    }

    private HBox infoCard(String title, String value, String imagePath, Runnable onClick) {
        Text lbl = text(title, 13, true, "#718078");
        Text val = text(value, 28, true, "#10543F");
        VBox words = new VBox(4, lbl, val);
        StackPane iconWrap = new StackPane(image(imagePath, 38, 38));
        iconWrap.setPrefSize(52, 52);
        iconWrap.setMinSize(52, 52);
        iconWrap.setStyle("-fx-background-color:#E5F4E9;-fx-background-radius:12px;");
        HBox card = new HBox(14, iconWrap, words);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setPadding(new Insets(16));
        card.setMinWidth(155);
        card.setMaxWidth(Double.MAX_VALUE);
        card.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;-fx-cursor:hand;");
        card.setOnMouseClicked(e -> { if (onClick != null) onClick.run(); });
        HBox.setHgrow(card, Priority.ALWAYS);
        addCardHover(card);
        return card;
    }

    private VBox sectionCard(String title, Node content) {
        Text hdr = text(title, 18, true, "#10543F");
        VBox box = new VBox(14, hdr, content);
        box.setPadding(new Insets(18));
        box.setMinHeight(120);
        box.setMaxWidth(Double.MAX_VALUE);
        box.setStyle("-fx-background-color:#FFFFFF;-fx-border-color:#D4E9DC;-fx-border-width:1.2;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        VBox.setVgrow(box, Priority.ALWAYS);
        addCardHover(box);
        return box;
    }

    private void addDivider(VBox box) {
        Region line = new Region();
        line.setPrefHeight(1);
        line.setMaxHeight(1);
        line.setStyle("-fx-background-color:#DCECE5;");
        box.getChildren().add(line);
    }

    public Node createView(
            String doctorDisplayName,
            long todaysAppointments,
            int uniquePatients,
            int totalRecords,
            long pendingReports,
            List<Appointment> upcomingAppointments,
            List<MedicalRecord> recentRecords,
            String syncStatusMessage,
            Runnable onRefresh,
            Consumer<String> openPage,
            Consumer<Appointment> onOpenAppointment,
            Consumer<MedicalRecord> onOpenRecord
    ) {
        String greetingName = (doctorDisplayName == null || doctorDisplayName.isBlank())
                ? "Doctor" : doctorDisplayName.trim();
        Text title = text("Veterinarian Dashboard", 30, true, "#10543F");
        Text subtitle = text("Welcome back, " + greetingName + "!", 15, false, "#718078");

        Button refreshBtn = actionButton("↻ Refresh", onRefresh != null ? onRefresh : () -> {});
        refreshBtn.setPrefHeight(38);
        refreshBtn.setMinWidth(112);
        Label syncLbl = new Label(syncStatusMessage != null ? syncStatusMessage : "");
        syncLbl.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#16815F;");

        Region headingSpacer = new Region();
        HBox.setHgrow(headingSpacer, Priority.ALWAYS);
        HBox heading = new HBox(15,
                new VBox(4, title, subtitle, syncLbl),
                headingSpacer,
                refreshBtn);
        heading.setAlignment(Pos.CENTER_LEFT);

        // LIVE STATISTICS (no hardcoded numbers)
        HBox stats = new HBox(14,
                infoCard("Today's Appointments", String.valueOf(todaysAppointments),
                        "heartline.jpg", () -> openPage.accept("Today's Appointments")),
                infoCard("Patients", String.valueOf(uniquePatients),
                        "userrr.png", () -> openPage.accept("Patient Management")),
                infoCard("Medical Records", String.valueOf(totalRecords),
                        "medical records paw green.jpg", () -> openPage.accept("Medical Records")),
                infoCard("Pending Reports", String.valueOf(pendingReports),
                        "pending reports green.jpg", () -> openPage.accept("Medical Records"))
        );

        // LIVE UPCOMING APPOINTMENTS (modern rounded cards preserving exact handlers & data)
        VBox appointmentsBox = new VBox(10);
        if (upcomingAppointments == null || upcomingAppointments.isEmpty()) {
            Label empty = new Label("No appointments assigned to you yet.");
            empty.setStyle("-fx-text-fill:#718078;-fx-font-size:13px;-fx-padding:14 0;");
            appointmentsBox.getChildren().add(empty);
        } else {
            int limit = Math.min(6, upcomingAppointments.size());
            for (int i = 0; i < limit; i++) {
                Appointment a = upcomingAppointments.get(i);
                Label statusPill = new Label(a.getDisplayStatus());
                String sBg = statusBgColor(a.getStatus());
                String sFg = statusFgColor(a.getStatus());
                statusPill.setStyle("-fx-background-color:" + sBg + ";-fx-text-fill:" + sFg + ";"
                        + "-fx-font-size:10.5px;-fx-font-weight:bold;-fx-padding:4px 11px;"
                        + "-fx-background-radius:999px;");

                Text petHeading = text(a.getPetName() + " (" + a.getAnimalType() + ")", 14, true, "#26352E");
                Region topSpacer = new Region();
                HBox.setHgrow(topSpacer, Priority.ALWAYS);
                HBox topRow = new HBox(10, petHeading, topSpacer, statusPill);
                topRow.setAlignment(Pos.CENTER_LEFT);

                Text ownerMeta = text("Owner: " + (a.getUserName().isBlank() ? "Pet Owner" : a.getUserName())
                        + (a.getReason().isBlank() ? "" : "  •  " + a.getReason()), 12, false, "#718078");

                Label dateTimeBadge = new Label(a.getDate() + "  •  " + a.getTime());
                dateTimeBadge.setStyle("-fx-background-color:#E5F4E9;-fx-text-fill:#10543F;"
                        + "-fx-font-size:11px;-fx-font-weight:bold;-fx-padding:4px 10px;"
                        + "-fx-background-radius:8px;");

                Label typeBadge = new Label(a.getConsultationTypeDisplay());
                typeBadge.setStyle("-fx-background-color:#F3FAF5;-fx-text-fill:#16815F;-fx-border-color:#D4E9DC;"
                        + "-fx-border-radius:8px;-fx-font-size:11px;-fx-font-weight:bold;-fx-padding:3px 9px;"
                        + "-fx-background-radius:8px;");
                HBox badgeRow = new HBox(8, dateTimeBadge, typeBadge);
                badgeRow.setAlignment(Pos.CENTER_LEFT);

                VBox card = new VBox(7, topRow, ownerMeta, badgeRow);
                card.setPadding(new Insets(13, 15, 13, 15));
                String normalStyle = "-fx-background-color:#F3FAF5;-fx-border-color:#D4E9DC;-fx-border-width:1.1;"
                        + "-fx-border-radius:13px;-fx-background-radius:13px;-fx-cursor:hand;";
                String hoverStyle = "-fx-background-color:#E5F4E9;-fx-border-color:#16815F;-fx-border-width:1.2;"
                        + "-fx-border-radius:13px;-fx-background-radius:13px;-fx-cursor:hand;";
                card.setStyle(normalStyle);
                card.setEffect(new DropShadow(8, 0, 2, Color.rgb(16, 84, 63, 0.06)));
                card.setOnMouseEntered(e -> card.setStyle(hoverStyle));
                card.setOnMouseExited(e -> card.setStyle(normalStyle));
                card.setOnMouseClicked(e -> { if (onOpenAppointment != null) onOpenAppointment.accept(a); });
                appointmentsBox.getChildren().add(card);
            }
        }
        HBox appointmentActions = new HBox(actionButton("View All Appointments  →",
                () -> openPage.accept("All Appointments")));
        appointmentActions.setAlignment(Pos.CENTER_RIGHT);
        appointmentActions.setPadding(new Insets(8, 0, 0, 0));
        appointmentsBox.getChildren().add(appointmentActions);

        // LIVE RECENT MEDICAL RECORDS
        VBox recordsBox = new VBox(5);
        if (recentRecords == null || recentRecords.isEmpty()) {
            Label empty = new Label("No medical records created yet.");
            empty.setStyle("-fx-text-fill:#718A82;-fx-font-size:13px;-fx-padding:12 0;");
            recordsBox.getChildren().add(empty);
        } else {
            int limit = Math.min(6, recentRecords.size());
            for (int i = 0; i < limit; i++) {
                MedicalRecord r = recentRecords.get(i);
                VBox details = new VBox(4,
                        text(r.getPatientName() + " (" + r.getAnimalType() + ")", 15, true, "#164E41"),
                        text(r.getRecordType() + " • " + r.getDiagnosis(), 13, false, "#718A82"));
                Region sp = new Region();
                HBox.setHgrow(sp, Priority.ALWAYS);
                HBox row = new HBox(12, details, sp, text(r.getDisplayDate(), 12, false, "#52796F"));
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(8, 6, 8, 6));
                row.setStyle("-fx-background-radius:8px;-fx-cursor:hand;");
                row.setOnMouseEntered(e -> row.setStyle("-fx-background-color:#F0FAF5;-fx-background-radius:8px;-fx-cursor:hand;"));
                row.setOnMouseExited(e -> row.setStyle("-fx-background-radius:8px;-fx-cursor:hand;"));
                row.setOnMouseClicked(e -> { if (onOpenRecord != null) onOpenRecord.accept(r); });
                recordsBox.getChildren().add(row);
                if (i < limit - 1) addDivider(recordsBox);
            }
        }
        HBox recActions = new HBox(actionButton("View All Records  →",
                () -> openPage.accept("All Medical Records")));
        recActions.setAlignment(Pos.CENTER_RIGHT);
        recActions.setPadding(new Insets(8, 0, 0, 0));
        recordsBox.getChildren().add(recActions);

        VBox leftColumn = sectionCard("Upcoming Appointments", appointmentsBox);
        VBox rightColumn = sectionCard("Recent Medical Records", recordsBox);

        HBox lower = new HBox(18, leftColumn, rightColumn);
        lower.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(leftColumn, Priority.ALWAYS);
        HBox.setHgrow(rightColumn, Priority.ALWAYS);
        leftColumn.setPrefWidth(540);
        rightColumn.setPrefWidth(480);

        VBox content = new VBox(16, heading, stats, lower);
        content.setPadding(new Insets(18));
        content.setMinWidth(0);
        content.setFillWidth(true);
        content.setMaxWidth(Double.MAX_VALUE);
        content.setStyle("-fx-background-color:#F3FAF5;");

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setStyle("-fx-background-color:transparent;-fx-background:transparent;");
        com.techyuva.view.User.Sidebar.makeVerticalScrollBarSlim(scroll);
        return scroll;
    }

    private static String statusBgColor(String status) {
        if (status == null) return "#E5F4E9";
        return switch (status.toUpperCase()) {
            case "PENDING" -> "#FEF3C7";
            case "APPROVED", "ACCEPTED", "CONFIRMED" -> "#DCFCE7";
            case "COMPLETED" -> "#DBEAFE";
            case "REJECTED", "CANCELLED" -> "#FEE2E2";
            default -> "#E5F4E9";
        };
    }

    private static String statusFgColor(String status) {
        if (status == null) return "#10543F";
        return switch (status.toUpperCase()) {
            case "PENDING" -> "#92400E";
            case "APPROVED", "ACCEPTED", "CONFIRMED" -> "#166534";
            case "COMPLETED" -> "#1D4ED8";
            case "REJECTED", "CANCELLED" -> "#991B1B";
            default -> "#10543F";
        };
    }
}
