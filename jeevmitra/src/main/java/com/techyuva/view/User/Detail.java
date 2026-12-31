package com.techyuva.view.User;

import com.techyuva.model.Appointment;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;

public class Detail {

    public Scene getDetailScene(Runnable backtoHome) {
        return getDetailScene(backtoHome, null);
    }

    public Scene getDetailScene(Runnable backtoHome, Appointment apt) {

        Text t1 = new Text("Appointment Details");
        t1.setStyle("-fx-font-size:26px;-fx-font-weight:bold;-fx-fill:#145a41;");
        Text subtitle = new Text("View your upcoming veterinary consultation details.");
        subtitle.setStyle("-fx-font-size:13px;-fx-fill:#668078;");
        HBox header = new HBox(new VBox(3, t1, subtitle));
        header.setAlignment(Pos.CENTER_LEFT);

        // DATABASE (pude ithe): SELECT * FROM appointments WHERE id = ?
        Label vetTitle = new Label("Veterinarian");
        vetTitle.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:#668078;");
        String docText = (apt != null && !apt.getDoctorName().isBlank()) ? "Dr. " + apt.getDoctorName() : "Dr. Sneha Patil";
        Text t2 = new Text(docText);
        t2.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-fill:#145a41;");

        String statusStr = apt != null ? apt.getDisplayStatus() : "Upcoming";
        String pillBg = switch (statusStr) {
            case "CONFIRMED" -> "#16804A";
            case "COMPLETED" -> "#0F766E";
            case "REJECTED", "CANCELLED" -> "#B91C1C";
            case "RESCHEDULE_REQUESTED" -> "#2563EB";
            case "PENDING" -> "#B7791F";
            default -> "#E4F6EE";
        };
        String pillFg = "Upcoming".equals(statusStr) ? "#1e6b4f" : "white";
        Label statusPill = new Label(statusStr);
        statusPill.setStyle("-fx-background-color:" + pillBg + ";-fx-text-fill:" + pillFg + ";"
                + "-fx-font-size:12px;-fx-font-weight:bold;-fx-padding:5px 14px;"
                + "-fx-background-radius:999px;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox cardTop = new HBox(12, new VBox(3, vetTitle, t2), spacer, statusPill);
        cardTop.setAlignment(Pos.CENTER_LEFT);

        String dateStr = (apt != null && !apt.getDate().isBlank()) ? apt.getDate() : "25 Oct 2025";
        String timeStr = (apt != null && !apt.getTime().isBlank()) ? apt.getTime() : "10:00 AM";

        Label dateBadge = new Label("📅  " + dateStr);
        dateBadge.setStyle("-fx-background-color:#F4FBF7;-fx-border-color:#DCEAE5;"
                + "-fx-border-radius:9px;-fx-background-radius:9px;-fx-padding:8px 14px;"
                + "-fx-font-size:13.5px;-fx-font-weight:bold;-fx-text-fill:#245B4B;");

        Label timeBadge = new Label("🕒  " + timeStr);
        timeBadge.setStyle("-fx-background-color:#F4FBF7;-fx-border-color:#DCEAE5;"
                + "-fx-border-radius:9px;-fx-background-radius:9px;-fx-padding:8px 14px;"
                + "-fx-font-size:13.5px;-fx-font-weight:bold;-fx-text-fill:#245B4B;");

        HBox scheduleBadges = new HBox(12, dateBadge, timeBadge);
        scheduleBadges.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(16, cardTop, scheduleBadges);
        if (apt != null) {
            Label meta = new Label(
                "Appointment ID: " + apt.getAppointmentId()
                + "\nPet: " + apt.getAnimalSummary()
                + "\nOwner: " + apt.getUserName()
                + "\nReason: " + apt.getReason()
                + "\nMode: " + apt.getConsultationTypeDisplay()
                + (apt.getRejectionReason().isBlank() ? "" : "\nRejection Reason: " + apt.getRejectionReason())
                + (apt.getNotes().isBlank() ? "" : "\nNotes: " + apt.getNotes())
            );
            meta.setWrapText(true);
            meta.setStyle("-fx-font-size:13px;-fx-text-fill:#245B4B;-fx-line-spacing:4;");
            card.getChildren().add(meta);
        }
        card.setPadding(new Insets(22));
        card.setMaxWidth(600);
        card.setStyle("-fx-background-color:white;-fx-border-color:#DCEAE5;"
                + "-fx-border-radius:16px;-fx-background-radius:16px;");
        card.setEffect(new DropShadow(14, 0, 4, Color.rgb(6, 78, 59, 0.08)));

        VBox vb = new VBox(20, header, card);
        vb.setPadding(new Insets(26));
        vb.setStyle("-fx-background-color:#F7FCFA;");

        // sidebar ekda banvla ahe (Sidebar.java), ithe fakt lavaycha
        HBox root = new HBox(0, Sidebar.create("Dashboard"), vb);
        HBox.setHgrow(vb, Priority.ALWAYS);

        return com.techyuva.view.Login.NavigationManager.createSizedScene(root);
    }
}
