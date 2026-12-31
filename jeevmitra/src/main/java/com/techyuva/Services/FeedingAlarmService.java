package com.techyuva.Services;

import com.techyuva.dao.FeedingReminderDao;
import com.techyuva.model.FeedingReminder;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import java.awt.SystemTray;
import java.awt.Toolkit;
import java.awt.TrayIcon;
import java.io.BufferedInputStream;
import java.io.InputStream;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Background feeding alarm scheduler & looping WAV audio player.
 * Uses standard javax.sound.sampled.Clip (no extra JavaFX media module required).
 * Persists across page navigation and while the window is minimized.
 */
public final class FeedingAlarmService {

    private static final FeedingAlarmService INSTANCE = new FeedingAlarmService();
    private static final String ALARM_WAV_RESOURCE = "/assets/sounds/feeding_alarm.wav";

    private final FeedingReminderDao dao = new FeedingReminderDao();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "jeevmitra-feeding-alarms");
        t.setDaemon(true);
        return t;
    });

    private final Map<String, ScheduledFuture<?>> scheduledTasks = new ConcurrentHashMap<>();
    private final Set<String> activePopups = ConcurrentHashMap.newKeySet();

    private Clip activeClip;
    private Runnable onDataChangedCallback;

    private FeedingAlarmService() { }

    public static FeedingAlarmService getInstance() {
        return INSTANCE;
    }

    public void setOnDataChanged(Runnable callback) {
        this.onDataChangedCallback = callback;
    }

    /** Restores and schedules all future PENDING reminders from Firestore on startup/login. */
    public void restoreFutureAlarmsFromFirestore() {
        SessionManager s = SessionManager.getInstance();
        if (!s.isAuthenticated()) return;
        dao.fetchRemindersForUser(s.getCurrentUser(), s.getIdToken())
                .whenComplete((list, err) -> {
                    if (err == null && list != null) {
                        syncAndScheduleAll(list);
                    }
                });
    }

    public void syncAndScheduleAll(List<FeedingReminder> reminders) {
        cancelAllScheduled();
        if (reminders == null) return;
        LocalDateTime now = LocalDateTime.now();
        for (FeedingReminder r : reminders) {
            if (!r.isPending()) continue;
            LocalDateTime dt = r.getScheduledDateTime();
            // Do NOT ring old past reminders or completed/cancelled ones.
            if (dt == null || !dt.isAfter(now)) continue;
            scheduleExact(r, dt);
        }
    }

    public void scheduleReminder(FeedingReminder r) {
        cancelAlarm(r.getReminderId());
        if (!r.isPending()) return;
        LocalDateTime dt = r.getScheduledDateTime();
        if (dt != null && dt.isAfter(LocalDateTime.now())) {
            scheduleExact(r, dt);
        }
    }

    public void scheduleSnooze(FeedingReminder r, int minutes) {
        cancelAlarm(r.getReminderId());
        LocalDateTime next = LocalDateTime.now().plusMinutes(Math.max(1, minutes));
        scheduleExact(r, next);
    }

    private void scheduleExact(FeedingReminder r, LocalDateTime target) {
        long delayMs = Duration.between(LocalDateTime.now(), target).toMillis();
        if (delayMs <= 0) return;
        ScheduledFuture<?> future = scheduler.schedule(
                () -> triggerAlarm(r),
                delayMs,
                TimeUnit.MILLISECONDS);
        scheduledTasks.put(r.getReminderId(), future);
    }

    public void cancelAlarm(String reminderId) {
        if (reminderId == null) return;
        ScheduledFuture<?> f = scheduledTasks.remove(reminderId);
        if (f != null) f.cancel(false);
    }

    public void cancelAllScheduled() {
        for (ScheduledFuture<?> f : scheduledTasks.values()) {
            f.cancel(false);
        }
        scheduledTasks.clear();
        stopSound();
    }

    private void triggerAlarm(FeedingReminder r) {
        scheduledTasks.remove(r.getReminderId());
        if (!SessionManager.getInstance().isAuthenticated()) return;
        if (!activePopups.add(r.getReminderId())) return; // prevent duplicate popups/sounds

        showDesktopNotification(r);
        startLoopingSound();
        Platform.runLater(() -> showAlarmPopup(r));
    }

    private synchronized void startLoopingSound() {
        stopSound();
        try {
            InputStream raw = FeedingAlarmService.class.getResourceAsStream(ALARM_WAV_RESOURCE);
            if (raw != null) {
                try (AudioInputStream ais = AudioSystem.getAudioInputStream(new BufferedInputStream(raw))) {
                    Clip clip = AudioSystem.getClip();
                    clip.open(ais);
                    clip.loop(Clip.LOOP_CONTINUOUSLY);
                    activeClip = clip;
                    return;
                }
            }
        } catch (Exception ex) {
            System.err.println("[FeedingAlarmService] WAV playback failed, using beep fallback: " + ex.getMessage());
        }
        try {
            Toolkit.getDefaultToolkit().beep();
        } catch (Exception ignored) { }
    }

    public synchronized void stopSound() {
        if (activeClip != null) {
            try {
                activeClip.stop();
                activeClip.close();
            } catch (Exception ignored) { }
            activeClip = null;
        }
    }

    private void showDesktopNotification(FeedingReminder r) {
        try {
            if (!SystemTray.isSupported()) return;
            SystemTray tray = SystemTray.getSystemTray();
            java.awt.Image icon = Toolkit.getDefaultToolkit().createImage(new byte[0]);
            TrayIcon trayIcon = new TrayIcon(icon, "JeevMitra Feeding Alarm");
            trayIcon.setImageAutoSize(true);
            tray.add(trayIcon);
            trayIcon.displayMessage(
                    "Feeding Time — " + r.getPetName(),
                    "It's time to feed " + r.getPetName() + " (" + r.getFoodType() + ", " + r.getFoodQuantity() + ").",
                    TrayIcon.MessageType.INFO);
            scheduler.schedule(() -> tray.remove(trayIcon), 12, TimeUnit.SECONDS);
        } catch (Exception ignored) { }
    }

    private void showAlarmPopup(FeedingReminder r) {
        Stage stage = new Stage();
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.setAlwaysOnTop(true);
        stage.setTitle("Feeding Alarm — " + r.getPetName());

        Label banner = new Label("⏰  Feeding Time! It's time to feed your pet.");
        banner.setWrapText(true);
        banner.setStyle("-fx-font-size:17px;-fx-font-weight:bold;-fx-text-fill:#0b3f31;");

        ImageView photo = new ImageView();
        photo.setFitWidth(110);
        photo.setFitHeight(84);
        photo.setPreserveRatio(true);
        try {
            InputStream ps = FeedingAlarmService.class.getResourceAsStream(r.getPhotoPath());
            if (ps != null) photo.setImage(new Image(ps));
        } catch (Exception ignored) { }

        Label details = new Label(
                "Pet: " + r.getPetName() + " (" + r.getAnimalType() + ")\n"
                + "Feeding Time: " + r.getDisplayTime() + "  •  " + r.getDisplayDate() + "\n"
                + "Food: " + r.getFoodType() + " (" + r.getFoodQuantity() + ")"
                + (r.getSpecialInstructions().isBlank() ? "" : "\nNotes: " + r.getSpecialInstructions()));
        details.setWrapText(true);
        details.setStyle("-fx-font-size:13px;-fx-text-fill:#21483A;");

        HBox infoRow = new HBox(14, photo, details);
        infoRow.setAlignment(Pos.CENTER_LEFT);

        Button fedBtn = new Button("✓ Mark as Fed");
        fedBtn.setStyle("-fx-background-color:#12684f;-fx-text-fill:white;-fx-font-weight:bold;"
                + "-fx-background-radius:8;-fx-padding:9 14;-fx-cursor:hand;");
        fedBtn.setOnAction(e -> {
            stopSound();
            activePopups.remove(r.getReminderId());
            stage.close();
            SessionManager s = SessionManager.getInstance();
            if (s.isAuthenticated()) {
                dao.markAsFed(r.getReminderId(), s.getIdToken()).whenComplete((v, err) -> {
                    if (onDataChangedCallback != null) Platform.runLater(onDataChangedCallback);
                });
            }
        });

        Button snoozeBtn = new Button("⏱ Snooze 5 Minutes");
        snoozeBtn.setStyle("-fx-background-color:#2563EB;-fx-text-fill:white;-fx-font-weight:bold;"
                + "-fx-background-radius:8;-fx-padding:9 14;-fx-cursor:hand;");
        snoozeBtn.setOnAction(e -> {
            stopSound();
            activePopups.remove(r.getReminderId());
            stage.close();
            scheduleSnooze(r, 5);
        });

        Button dismissBtn = new Button("Dismiss");
        dismissBtn.setStyle("-fx-background-color:#E2E8F0;-fx-text-fill:#1E293B;-fx-font-weight:bold;"
                + "-fx-background-radius:8;-fx-padding:9 14;-fx-cursor:hand;");
        dismissBtn.setOnAction(e -> {
            stopSound();
            activePopups.remove(r.getReminderId());
            stage.close();
        });

        stage.setOnCloseRequest(e -> {
            stopSound();
            activePopups.remove(r.getReminderId());
        });

        HBox btns = new HBox(10, fedBtn, snoozeBtn, dismissBtn);
        btns.setAlignment(Pos.CENTER_RIGHT);

        VBox box = new VBox(14, banner, infoRow, btns);
        box.setPadding(new Insets(20));
        box.setStyle("-fx-background-color:#f2faf6;");
        stage.setScene(new Scene(box, 470, 220));
        stage.show();
        stage.toFront();
    }
}
