package com.techyuva.view.Admin;

import com.techyuva.Services.FirebaseAuthService;
import com.techyuva.Services.SessionManager;
import com.techyuva.dao.admindao.AdminDashboardDao;
import com.techyuva.model.UserProfile;

import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.PrintWriter;
import java.util.List;
import java.util.Locale;

/**
 * Admin User Management page backed by real Cloud Firestore users collection.
 */
public class UsersPage extends VBox {

    private final String green = "#075747";
    private final String darkGreen = "#034638";
    private final String background = "#F4FAF8";

    private final AdminDashboardDao dao = new AdminDashboardDao();
    private final ObservableList<UserProfile> users = FXCollections.observableArrayList();
    private final FilteredList<UserProfile> filteredUsers = new FilteredList<>(users, u -> true);
    private final TableView<UserProfile> table = new TableView<>();

    private final Label totalValue = new Label("0");
    private final Label activeValue = new Label("0");
    private final Label blockedValue = new Label("0");
    private final Label syncStatus = new Label("Loading registered users from Firebase...");

    private final TextField searchField = new TextField();
    private final ComboBox<String> statusFilter = new ComboBox<>();
    private final ComboBox<String> roleFilter = new ComboBox<>();

    public UsersPage(Runnable backAction) {
        setSpacing(16);
        setPadding(new Insets(22, 26, 26, 26));
        setFillWidth(true);
        setStyle("-fx-background-color: " + AdminUiStyle.LIGHT_BG + ";");

        // Back button removed per redesign requirements (sidebar navigation unchanged)
        Label heading = new Label("Users");
        heading.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DEEP_TEAL + ";");
        Label subtitle = new Label("Manage registered users loaded live from Firebase Firestore.");
        subtitle.setStyle("-fx-font-size:13px;-fx-text-fill:" + AdminUiStyle.MUTED_TEXT + ";");
        VBox headerCard = new VBox(4, heading, subtitle);
        headerCard.setPadding(new Insets(18, 22, 18, 22));
        AdminUiStyle.styleWhiteCard(headerCard);

        GridPane stats = new GridPane();
        stats.setHgap(14);
        stats.setMaxWidth(Double.MAX_VALUE);
        for (int i = 0; i < 3; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(33.3333);
            cc.setHgrow(Priority.ALWAYS);
            stats.getColumnConstraints().add(cc);
        }
        VBox cTotal = AdminUiStyle.statCard("Total Users", totalValue, "#0F766E", null);
        VBox cActive = AdminUiStyle.statCard("Active Users", activeValue, "#16A34A", null);
        VBox cBlocked = AdminUiStyle.statCard("Blocked / Inactive", blockedValue, "#E76F51", null);
        stats.add(cTotal, 0, 0);
        stats.add(cActive, 1, 0);
        stats.add(cBlocked, 2, 0);
        GridPane.setHgrow(cTotal, Priority.ALWAYS);
        GridPane.setHgrow(cActive, Priority.ALWAYS);
        GridPane.setHgrow(cBlocked, Priority.ALWAYS);

        searchField.setPromptText("Search by name, email, phone, role, or UID...");
        AdminUiStyle.styleInput(searchField);
        searchField.textProperty().addListener((obs, o, n) -> applyFilters());

        statusFilter.getItems().addAll("All Status", "Active", "Blocked");
        statusFilter.setValue("All Status");
        statusFilter.setPrefWidth(132);
        AdminUiStyle.styleInput(statusFilter);
        statusFilter.setOnAction(e -> applyFilters());

        roleFilter.getItems().addAll("All Roles", "USER", "DOCTOR", "RESCUE", "ADMIN");
        roleFilter.setValue("All Roles");
        roleFilter.setPrefWidth(128);
        AdminUiStyle.styleInput(roleFilter);
        roleFilter.setOnAction(e -> applyFilters());

        Button refreshButton = new Button("↻ Refresh");
        AdminUiStyle.stylePrimaryButton(refreshButton, AdminUiStyle.PRIMARY_TEAL, AdminUiStyle.DEEP_TEAL);
        refreshButton.setOnAction(e -> loadUsersFromFirebase());

        Button exportButton = new Button("Export CSV");
        AdminUiStyle.stylePrimaryButton(exportButton, AdminUiStyle.SLATE_BLUE, AdminUiStyle.DEEP_TEAL);
        exportButton.setOnAction(e -> exportUsers());

        HBox searchRow = new HBox(10, searchField, roleFilter, statusFilter, refreshButton, exportButton);
        searchRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(searchField, Priority.ALWAYS);

        VBox filterCard = new VBox(searchRow);
        filterCard.setPadding(new Insets(14, 18, 14, 18));
        AdminUiStyle.styleWhiteCard(filterCard);

        syncStatus.setStyle("-fx-font-size:12px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.MUTED_TEXT + ";");

        configureTable();
        table.setItems(filteredUsers);
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.setMinWidth(0);
        table.setMaxWidth(Double.MAX_VALUE);
        table.setPrefHeight(430);
        table.setMinHeight(300);
        table.setPlaceholder(new Label("No users found in Firebase."));
        AdminUiStyle.installTableDesign(table, 48);

        Label tableTitle = new Label("Registered Users");
        tableTitle.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:" + AdminUiStyle.DEEP_TEAL + ";");
        HBox tableHdr = new HBox(12, tableTitle, new Region(), syncStatus);
        HBox.setHgrow(tableHdr.getChildren().get(1), Priority.ALWAYS);
        tableHdr.setAlignment(Pos.CENTER_LEFT);

        VBox tableCard = new VBox(12, tableHdr, table);
        tableCard.setMinWidth(0);
        tableCard.setMaxWidth(Double.MAX_VALUE);
        tableCard.setPadding(new Insets(18, 20, 18, 20));
        AdminUiStyle.styleWhiteCard(tableCard);
        VBox.setVgrow(table, Priority.ALWAYS);

        getChildren().addAll(headerCard, stats, filterCard, tableCard);
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        loadUsersFromFirebase();
    }

    private void loadUsersFromFirebase() {
        String idToken = SessionManager.getInstance().getIdToken();
        syncStatus.setText("Loading users from Firebase...");
        dao.fetchAllUsers(idToken).whenComplete((list, err) -> Platform.runLater(() -> {
            if (err != null) {
                syncStatus.setText("Error loading users: " + FirebaseAuthService.extractUserMessage(err));
                return;
            }
            users.setAll(list);
            updateStatistics(list);
            applyFilters();
            syncStatus.setText("Loaded " + list.size() + " registered account(s) from Firebase.");
        }));
    }

    private void configureTable() {
        TableColumn<UserProfile, String> idCol = new TableColumn<>("UID");
        idCol.setCellValueFactory(d -> new SimpleStringProperty(safe(d.getValue().getUid())));
        idCol.setPrefWidth(138);
        idCol.setMinWidth(115);

        TableColumn<UserProfile, String> nameCol = new TableColumn<>("Name");
        nameCol.setCellValueFactory(d -> new SimpleStringProperty(safe(d.getValue().getDisplayName())));
        nameCol.setPrefWidth(142);
        nameCol.setMinWidth(115);

        TableColumn<UserProfile, String> emailCol = new TableColumn<>("Email");
        emailCol.setCellValueFactory(d -> new SimpleStringProperty(safe(d.getValue().getEmail())));
        emailCol.setPrefWidth(190);
        emailCol.setMinWidth(150);

        TableColumn<UserProfile, String> phoneCol = new TableColumn<>("Phone");
        phoneCol.setCellValueFactory(d -> new SimpleStringProperty(safe(d.getValue().getMobileNumber())));
        phoneCol.setPrefWidth(112);
        phoneCol.setMinWidth(100);

        TableColumn<UserProfile, String> roleCol = new TableColumn<>("Role");
        roleCol.setCellValueFactory(d -> new SimpleStringProperty(safe(d.getValue().getRole())));
        roleCol.setPrefWidth(102);
        roleCol.setMinWidth(90);
        roleCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String role, boolean empty) {
                super.updateItem(role, empty);
                if (empty || role == null || role.isBlank()) {
                    setText(null);
                    setGraphic(null);
                } else {
                    String up = role.trim().toUpperCase(Locale.ROOT);
                    String[] c = switch (up) {
                        case "ADMIN" -> new String[]{"#0F4C5C", "#FFFFFF"};
                        case "DOCTOR" -> new String[]{"#DBEAFE", "#1D4ED8"};
                        case "RESCUE" -> new String[]{"#CCFBF1", "#0F766E"};
                        default -> new String[]{"#F1F5F9", "#334155"};
                    };
                    setText(null);
                    setGraphic(AdminUiStyle.pillBadge(up, c[0], c[1]));
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<UserProfile, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(displayStatus(d.getValue())));
        statusCol.setPrefWidth(100);
        statusCol.setMinWidth(90);
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    boolean active = "Active".equalsIgnoreCase(status);
                    setText(null);
                    setGraphic(AdminUiStyle.pillBadge(status,
                            active ? "#DCFCE7" : "#FEE2E2",
                            active ? "#166534" : "#991B1B"));
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        });

        TableColumn<UserProfile, Void> actionsCol = new TableColumn<>("Actions");
        actionsCol.setPrefWidth(168);
        actionsCol.setMinWidth(158);
        actionsCol.setCellFactory(col -> new TableCell<>() {
            private final Button viewBtn = new Button("View");
            private final Button toggleBtn = new Button("Block");
            private final HBox box = new HBox(6, viewBtn, toggleBtn);
            {
                AdminUiStyle.styleRowButton(viewBtn, AdminUiStyle.ACCENT_BLUE);
                box.setAlignment(Pos.CENTER_LEFT);
                viewBtn.setOnAction(e -> {
                    UserProfile u = current();
                    if (u != null) showDetails(u);
                });
                toggleBtn.setOnAction(e -> {
                    UserProfile u = current();
                    if (u != null) toggleStatus(u);
                });
            }
            private UserProfile current() {
                int i = getIndex();
                return (i >= 0 && i < getTableView().getItems().size()) ? getTableView().getItems().get(i) : null;
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                UserProfile u = empty ? null : current();
                if (u == null) { setGraphic(null); return; }
                boolean isActive = isActiveUser(u);
                toggleBtn.setText(isActive ? "Block" : "Activate");
                AdminUiStyle.styleRowButton(toggleBtn, isActive ? "#F59E0B" : "#16A34A");
                toggleBtn.setDisable("ADMIN".equalsIgnoreCase(u.getRole()));
                setGraphic(box);
            }
        });

        table.getColumns().setAll(idCol, nameCol, emailCol, phoneCol, roleCol, statusCol, actionsCol);
    }

    private void showDetails(UserProfile u) {
        Alert d = new Alert(Alert.AlertType.INFORMATION);
        d.setTitle("User Details");
        d.setHeaderText(safe(u.getDisplayName()) + " (" + safe(u.getRole()) + ")");
        d.setContentText(
                "UID: " + safe(u.getUid())
                + "\nEmail: " + safe(u.getEmail())
                + "\nPhone: " + safe(u.getMobileNumber())
                + "\nAddress: " + safe(u.getAddress())
                + "\nStatus: " + displayStatus(u)
                + "\nRole: " + safe(u.getRole()));
        d.showAndWait();
    }

    private void toggleStatus(UserProfile u) {
        boolean active = isActiveUser(u);
        String nextStatus = active ? "blocked" : "active";
        syncStatus.setText("Updating account status for " + safe(u.getDisplayName()) + "...");
        dao.updateUserStatus(u.getUid(), nextStatus, SessionManager.getInstance().getIdToken())
                .whenComplete((v, err) -> Platform.runLater(() -> {
                    if (err != null) {
                        Alert a = new Alert(Alert.AlertType.ERROR, FirebaseAuthService.extractUserMessage(err));
                        a.setHeaderText("Status Update Failed");
                        a.showAndWait();
                        return;
                    }
                    loadUsersFromFirebase();
                }));
    }

    private void exportUsers() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Users CSV");
        chooser.setInitialFileName("jeevmitra-users.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files", "*.csv"));
        File file = chooser.showSaveDialog(getScene() != null ? getScene().getWindow() : null);
        if (file == null) return;
        try (PrintWriter pw = new PrintWriter(file)) {
            pw.println("UID,Name,Email,Phone,Role,Status");
            for (UserProfile u : filteredUsers) {
                pw.printf("\"%s\",\"%s\",\"%s\",\"%s\",\"%s\",\"%s\"%n",
                        safe(u.getUid()), safe(u.getDisplayName()), safe(u.getEmail()),
                        safe(u.getMobileNumber()), safe(u.getRole()), displayStatus(u));
            }
            syncStatus.setText("Exported " + filteredUsers.size() + " user(s) to " + file.getName());
        } catch (Exception ex) {
            syncStatus.setText("Export failed: " + ex.getMessage());
        }
    }

    private void applyFilters() {
        String q = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        String sf = statusFilter.getValue();
        String rf = roleFilter.getValue();
        filteredUsers.setPredicate(u -> {
            if (rf != null && !"All Roles".equals(rf) && !rf.equalsIgnoreCase(safe(u.getRole()))) {
                return false;
            }
            if ("Active".equals(sf) && !isActiveUser(u)) return false;
            if ("Blocked".equals(sf) && isActiveUser(u)) return false;
            if (q.isEmpty()) return true;
            return safe(u.getUid()).toLowerCase(Locale.ROOT).contains(q)
                    || safe(u.getDisplayName()).toLowerCase(Locale.ROOT).contains(q)
                    || safe(u.getEmail()).toLowerCase(Locale.ROOT).contains(q)
                    || safe(u.getMobileNumber()).toLowerCase(Locale.ROOT).contains(q)
                    || safe(u.getRole()).toLowerCase(Locale.ROOT).contains(q);
        });
    }

    private void updateStatistics(List<UserProfile> list) {
        long active = list.stream().filter(UsersPage::isActiveUser).count();
        long blocked = list.size() - active;
        totalValue.setText(String.valueOf(list.size()));
        activeValue.setText(String.valueOf(active));
        blockedValue.setText(String.valueOf(blocked));
    }

    private static boolean isActiveUser(UserProfile u) {
        String s = u.getAccountStatus();
        return s == null || s.isBlank() || "ACTIVE".equalsIgnoreCase(s) || "APPROVED".equalsIgnoreCase(s);
    }

    private static String displayStatus(UserProfile u) {
        return isActiveUser(u) ? "Active" : "Blocked";
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private VBox createCard(String title, Label valueLabel) {
        Label t = makeLabel(title, 13, "#607D79", false);
        valueLabel.setFont(Font.font("Arial", FontWeight.BOLD, 28));
        valueLabel.setTextFill(Color.web(darkGreen));
        VBox card = new VBox(8, t, valueLabel);
        card.setPadding(new Insets(18));
        card.setStyle("-fx-background-color: white; -fx-background-radius: 12;"
                + "-fx-border-color: #E1ECE7; -fx-border-radius: 12;");
        return card;
    }

    private Label makeLabel(String text, int size, String color, boolean bold) {
        Label l = new Label(text);
        l.setFont(Font.font("Arial", bold ? FontWeight.BOLD : FontWeight.NORMAL, size));
        l.setTextFill(Color.web(color));
        return l;
    }

    private void styleButton(Button b, String color) {
        b.setStyle("-fx-background-color: " + color + "; -fx-text-fill: white;"
                + "-fx-font-weight: bold; -fx-background-radius: 8; -fx-padding: 9 14; -fx-cursor: hand;");
    }

    private void styleMini(Button b, String color) {
        b.setStyle("-fx-background-color: " + color + "; -fx-text-fill: white;"
                + "-fx-font-size: 11px; -fx-font-weight: bold; -fx-background-radius: 6;"
                + "-fx-padding: 5 9; -fx-cursor: hand;");
    }
}
