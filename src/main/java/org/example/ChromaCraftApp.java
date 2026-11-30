package org.example;

import java.util.ArrayList;
import java.util.List;
import javafx.application.Application;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;

public class ChromaCraftApp extends Application {

    static class ColorModel {
        private int r, g, b;

        ColorModel(int r, int g, int b) { setRgb(r, g, b); }

        void setRgb(int r, int g, int b) {
            this.r = Math.max(0, Math.min(255, r));
            this.g = Math.max(0, Math.min(255, g));
            this.b = Math.max(0, Math.min(255, b));
        }

        int getR() { return r; }
        int getG() { return g; }
        int getB() { return b; }
        ColorModel copy() { return new ColorModel(r, g, b); }
        String toHex() { return String.format("#%02X%02X%02X", r, g, b); }

        static ColorModel fromHex(String rawHex) {
            String hex = rawHex == null ? "" : rawHex.trim();
            if (hex.startsWith("#")) hex = hex.substring(1);
            if (hex.length() != 6) {
                throw new IllegalArgumentException("Gunakan format 6 digit HEX, misal #8E2635.");
            }
            int val = Integer.parseInt(hex, 16);
            return new ColorModel((val >> 16) & 0xFF, (val >> 8) & 0xFF, val & 0xFF);
        }

        double luminance() {
            return 0.2126 * toLinear(r / 255.0)
                    + 0.7152 * toLinear(g / 255.0)
                    + 0.0722 * toLinear(b / 255.0);
        }

        static double contrastRatio(ColorModel a, ColorModel b) {
            double light = Math.max(a.luminance(), b.luminance());
            double dark = Math.min(a.luminance(), b.luminance());
            return (light + 0.05) / (dark + 0.05);
        }

        static String contrastStatus(double ratio) {
            if (ratio >= 7.0) return "Sangat Jelas (AAA)";
            if (ratio >= 4.5) return "Jelas (AA)";
            if (ratio >= 3.0) return "Cukup (Teks Besar)";
            return "Kurang Kontras";
        }

        private static double toLinear(double c) {
            return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
        }
    }

    static class PaletteGenerator {
        static List<ColorModel> generate(ColorModel base, String mode) {
            java.awt.Color awt = new java.awt.Color(base.getR(), base.getG(), base.getB());
            float[] hsb = java.awt.Color.RGBtoHSB(awt.getRed(), awt.getGreen(), awt.getBlue(), null);
            float h = hsb[0], s = hsb[1], v = hsb[2];

            List<ColorModel> list = new ArrayList<>();
            list.add(base.copy());

            switch (mode) {
                case "Komplementer" -> {
                    list.add(fromHsb((h + 0.5f) % 1f, s, v));
                    list.add(fromHsb(h, clamp01(s * 0.5f), clamp01(v * 0.9f + 0.1f)));
                    list.add(fromHsb((h + 0.5f) % 1f, clamp01(s * 0.6f), clamp01(v * 0.75f)));
                }
                case "Analog" -> {
                    list.add(fromHsb((h + 0.083f) % 1f, s, v));
                    list.add(fromHsb((h - 0.083f + 1f) % 1f, s, v));
                    list.add(fromHsb((h + 0.166f) % 1f, clamp01(s * 0.8f), v));
                }
                case "Triadik" -> {
                    list.add(fromHsb((h + 1f / 3f) % 1f, s, v));
                    list.add(fromHsb((h + 2f / 3f) % 1f, s, v));
                    list.add(fromHsb(h, clamp01(s * 0.4f), clamp01(v * 0.95f)));
                }
                default -> {
                    list.add(fromHsb(h, s, clamp01(v * 0.7f)));
                    list.add(fromHsb(h, clamp01(s * 0.65f), clamp01(v + (1f - v) * 0.35f)));
                    list.add(fromHsb(h, clamp01(s * 0.35f), clamp01(v + (1f - v) * 0.6f)));
                }
            }
            return list;
        }

        private static ColorModel fromHsb(float h, float s, float b) {
            java.awt.Color c = new java.awt.Color(java.awt.Color.HSBtoRGB(h, s, b));
            return new ColorModel(c.getRed(), c.getGreen(), c.getBlue());
        }

        private static float clamp01(float v) { return Math.max(0.05f, Math.min(1.0f, v)); }
    }

    private final ColorModel accentColor = new ColorModel(142, 38, 53);
    private ColorModel bgColor = new ColorModel(248, 246, 242);
    private ColorModel textColor = new ColorModel(34, 34, 38);

    private VBox root;
    private VBox leftCard, rightCard;
    private Label lblTitle, lblR, lblG, lblB, lblSummary, lblContrast, lblStatus;
    private Button btnApply, btnCopy, btnRandom, btnSetBg, btnSetText;
    private Slider sliderR, sliderG, sliderB;
    private TextField txtHex;
    private ComboBox<String> cmbTarget, cmbHarmony;
    private HBox swatchesBox;
    private boolean updatingSliders = false;

    @Override
    public void start(Stage stage) {
        stage.setTitle("ChromaCraft — Laboratorium Warna JavaFX");

        lblTitle = new Label("ChromaCraft Lab");
        lblTitle.setFont(Font.font("System", FontWeight.BOLD, 20));

        String inputStyle = "-fx-background-color: #FFFFFF; -fx-text-fill: #18181B; -fx-border-color: #CBD5E1; -fx-border-radius: 5; -fx-background-radius: 5;";

        cmbTarget = new ComboBox<>(FXCollections.observableArrayList("Aksen", "Latar", "Teks"));
        cmbTarget.setValue("Aksen");
        cmbTarget.setStyle(inputStyle);
        cmbTarget.setOnAction(_e -> { syncSliders(); refreshView(); });

        txtHex = new TextField("#8E2635");
        txtHex.setPrefWidth(92);
        txtHex.setStyle(inputStyle);
        txtHex.setOnAction(_e -> applyHex());

        btnApply = new Button("Terapkan");
        btnApply.setOnAction(_e -> applyHex());

        btnCopy = new Button("Salin HEX");
        btnCopy.setOnAction(_e -> copyHex());

        HBox spacer = new HBox();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox topBar = new HBox(8, lblTitle, spacer, cmbTarget, txtHex, btnApply, btnCopy);
        topBar.setAlignment(Pos.CENTER_LEFT);

        lblR = new Label(); lblG = new Label(); lblB = new Label();
        sliderR = createSlider(accentColor.getR());
        sliderG = createSlider(accentColor.getG());
        sliderB = createSlider(accentColor.getB());

        btnRandom = new Button("Acak");
        btnRandom.setOnAction(_e -> randomizeColor());

        btnSetBg = new Button("Set Latar");
        btnSetBg.setOnAction(_e -> { bgColor = accentColor.copy(); lblStatus.setText("Latar: " + bgColor.toHex()); refreshView(); });

        btnSetText = new Button("Set Teks");
        btnSetText.setOnAction(_e -> { textColor = accentColor.copy(); lblStatus.setText("Teks: " + textColor.toHex()); refreshView(); });

        cmbHarmony = new ComboBox<>(FXCollections.observableArrayList("Komplementer", "Analog", "Triadik", "Monokromatik"));
        cmbHarmony.setValue("Komplementer");
        cmbHarmony.setStyle(inputStyle);
        cmbHarmony.setOnAction(_e -> refreshSwatches());

        swatchesBox = new HBox(8);
        swatchesBox.setPrefHeight(68);

        leftCard = new VBox(10,
                new Label("Racik RGB & Harmoni"),
                sliderRow("R", sliderR, lblR),
                sliderRow("G", sliderG, lblG),
                sliderRow("B", sliderB, lblB),
                new HBox(8, btnRandom, btnSetBg, btnSetText),
                new HBox(8, new Label("Pola:"), cmbHarmony),
                swatchesBox
        );
        leftCard.setPadding(new Insets(12));
        HBox.setHgrow(leftCard, Priority.ALWAYS);

        lblSummary = new Label();
        lblContrast = new Label();
        lblContrast.setFont(Font.font("System", FontWeight.BOLD, 13));
        lblStatus = new Label("Siap digunakan.");
        lblStatus.setWrapText(true);

        Label guide = new Label(
                "• Pilih Target (Aksen/Latar/Teks) lalu geser slider atau isi HEX.\n" +
                        "• Klik swatch harmoni untuk menguji warna aksen baru.\n" +
                        "• Rasio >= 4.5:1 (AA) atau >= 7.0:1 (AAA) nyaman dibaca."
        );
        guide.setWrapText(true);

        rightCard = new VBox(10, new Label("Kontras & Status Tema"), lblSummary, lblContrast, guide, lblStatus);
        rightCard.setPadding(new Insets(12));
        rightCard.setPrefWidth(320);

        HBox content = new HBox(12, leftCard, rightCard);
        VBox.setVgrow(content, Priority.ALWAYS);

        root = new VBox(12, topBar, content);
        root.setPadding(new Insets(16));

        refreshView();
        stage.setScene(new Scene(root, 860, 440));
        stage.setMinWidth(760);
        stage.setMinHeight(400);
        stage.show();
    }

    private HBox sliderRow(String name, Slider s, Label val) {
        HBox.setHgrow(s, Priority.ALWAYS);
        val.setMinWidth(30);
        HBox row = new HBox(8, new Label(name), s, val);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private Slider createSlider(int initial) {
        Slider s = new Slider(0, 255, initial);
        s.valueProperty().addListener((_o, _old, _new) -> {
            if (updatingSliders) return;
            currentTarget().setRgb(
                    (int) Math.round(sliderR.getValue()),
                    (int) Math.round(sliderG.getValue()),
                    (int) Math.round(sliderB.getValue())
            );
            refreshView();
        });
        return s;
    }

    private ColorModel currentTarget() {
        return switch (cmbTarget.getValue()) {
            case "Latar" -> bgColor;
            case "Teks" -> textColor;
            default -> accentColor;
        };
    }

    private void syncSliders() {
        ColorModel t = currentTarget();
        updatingSliders = true;
        sliderR.setValue(t.getR());
        sliderG.setValue(t.getG());
        sliderB.setValue(t.getB());
        updatingSliders = false;
    }

    private void applyHex() {
        try {
            ColorModel parsed = ColorModel.fromHex(txtHex.getText());
            currentTarget().setRgb(parsed.getR(), parsed.getG(), parsed.getB());
            syncSliders();
            lblStatus.setText("HEX " + parsed.toHex() + " diterapkan.");
            refreshView();
        } catch (IllegalArgumentException ex) {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("HEX Tidak Valid");
            alert.setHeaderText(null);
            alert.setContentText(ex.getMessage());
            alert.showAndWait();
        }
    }

    private void copyHex() {
        String hex = currentTarget().toHex();
        ClipboardContent content = new ClipboardContent();
        content.putString(hex);
        Clipboard.getSystemClipboard().setContent(content);
        lblStatus.setText("Disalin: " + hex);
    }

    private void randomizeColor() {
        currentTarget().setRgb((int) (Math.random() * 256), (int) (Math.random() * 256), (int) (Math.random() * 256));
        syncSliders();
        lblStatus.setText("Warna acak: " + currentTarget().toHex());
        refreshView();
    }

    private void refreshView() {
        ColorModel t = currentTarget();
        lblR.setText(String.valueOf(t.getR()));
        lblG.setText(String.valueOf(t.getG()));
        lblB.setText(String.valueOf(t.getB()));
        txtHex.setText(t.toHex());

        String bgHex = bgColor.toHex();
        String fgHex = textColor.toHex();
        String accHex = accentColor.toHex();
        String accFg = accentColor.luminance() > 0.45 ? "#111111" : "#FFFFFF";
        // Cardboard menyesuaikan arah kontras terhadap warna teks
        String cardBg = textColor.luminance() > 0.5 ? "#1F2229" : "#FFFFFF";

        root.setStyle("-fx-background-color: " + bgHex + ";");

        String cardStyle = "-fx-background-color: " + cardBg + "; -fx-background-radius: 10; -fx-border-color: " + accHex + "; -fx-border-width: 1.5; -fx-border-radius: 10;";
        leftCard.setStyle(cardStyle);
        rightCard.setStyle(cardStyle);

        String btnStyle = "-fx-background-color: " + accHex + "; -fx-text-fill: " + accFg + "; -fx-font-weight: bold; -fx-background-radius: 6; -fx-cursor: hand;";
        btnApply.setStyle(btnStyle);
        btnCopy.setStyle(btnStyle);
        btnRandom.setStyle(btnStyle);
        btnSetBg.setStyle(btnStyle);
        btnSetText.setStyle(btnStyle);

        root.lookupAll(".label").forEach(node -> {
            if (node instanceof Label lbl) lbl.setStyle("-fx-text-fill: " + fgHex + ";");
        });

        String inputStyle = "-fx-background-color: #FFFFFF; -fx-text-fill: #18181B; -fx-border-color: #CBD5E1; -fx-border-radius: 5; -fx-background-radius: 5;";
        cmbTarget.setStyle(inputStyle);
        txtHex.setStyle(inputStyle);
        cmbHarmony.setStyle(inputStyle);

        lblSummary.setText("Aksen: " + accHex + "  |  Latar: " + bgHex + "  |  Teks: " + fgHex);
        double ratio = ColorModel.contrastRatio(textColor, bgColor);
        lblContrast.setText(String.format("Kontras Teks vs Latar: %.2f:1 (%s)", ratio, ColorModel.contrastStatus(ratio)));

        refreshSwatches();
    }

    private void refreshSwatches() {
        swatchesBox.getChildren().clear();
        String fgOnSwatch;
        for (ColorModel c : PaletteGenerator.generate(accentColor, cmbHarmony.getValue())) {
            fgOnSwatch = c.luminance() > 0.45 ? "#111111" : "#FFFFFF";
            Label lbl = new Label(c.toHex());
            lbl.setStyle("-fx-text-fill: " + fgOnSwatch + "; -fx-font-weight: bold; -fx-font-size: 11px;");

            VBox box = new VBox(lbl);
            box.setAlignment(Pos.BOTTOM_CENTER);
            box.setPadding(new Insets(6));
            box.setPrefHeight(66);
            HBox.setHgrow(box, Priority.ALWAYS);
            box.setStyle("-fx-background-color: " + c.toHex() + "; -fx-background-radius: 8; -fx-cursor: hand;");
            box.setOnMouseClicked(_e -> {
                accentColor.setRgb(c.getR(), c.getG(), c.getB());
                if ("Aksen".equals(cmbTarget.getValue())) syncSliders();
                lblStatus.setText("Dipilih: " + c.toHex());
                refreshView();
            });
            swatchesBox.getChildren().add(box);
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}