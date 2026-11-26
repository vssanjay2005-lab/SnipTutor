package com.sniptutor;

import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.effect.DropShadow;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.awt.Robot;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.function.Consumer;
import javax.imageio.ImageIO;

public class SnippingOverlay {

    private double startX = -1, startY = -1;
    private double currentX = -1, currentY = -1;
    private double hoverX = -1, hoverY = -1;
    private boolean isDragging = false;
    private Stage overlayStage;
    private final Consumer<File> onCaptureCallback;

    public SnippingOverlay(Consumer<File> onCaptureCallback) {
        this.onCaptureCallback = onCaptureCallback;
    }

    public void show() {
        Platform.runLater(() -> {
            Rectangle2D primaryScreen = Screen.getPrimary().getBounds();
            double screenWidth = primaryScreen.getWidth();
            double screenHeight = primaryScreen.getHeight();

            hoverX = screenWidth / 2.0;
            hoverY = screenHeight / 2.0;

            Group root = new Group();
            Canvas canvas = new Canvas(screenWidth, screenHeight);
            GraphicsContext gc = canvas.getGraphicsContext2D();

            drawRichOverlay(gc, screenWidth, screenHeight, 0, 0, 0, 0);

            canvas.setOnMouseMoved(e -> {
                hoverX = e.getScreenX();
                hoverY = e.getScreenY();
                drawRichOverlay(gc, screenWidth, screenHeight, 0, 0, 0, 0);
            });

            canvas.setOnMousePressed(e -> {
                startX = e.getScreenX();
                startY = e.getScreenY();
                currentX = startX;
                currentY = startY;
                hoverX = startX;
                hoverY = startY;
                isDragging = true;
            });

            canvas.setOnMouseDragged(e -> {
                currentX = e.getScreenX();
                currentY = e.getScreenY();
                hoverX = currentX;
                hoverY = currentY;

                double x = Math.min(startX, currentX);
                double y = Math.min(startY, currentY);
                double width = Math.abs(currentX - startX);
                double height = Math.abs(currentY - startY);

                drawRichOverlay(gc, screenWidth, screenHeight, x, y, width, height);
            });

            canvas.setOnMouseReleased(e -> {
                double endX = e.getScreenX();
                double endY = e.getScreenY();
                isDragging = false;

                overlayStage.hide();
                overlayStage.close();

                int captureX = (int) Math.min(startX, endX);
                int captureY = (int) Math.min(startY, endY);
                int captureWidth = (int) Math.abs(endX - startX);
                int captureHeight = (int) Math.abs(endY - startY);

                if (captureWidth > 5 && captureHeight > 5) {
                    new Thread(() -> {
                        try { Thread.sleep(60); } catch (Exception ignored) {}
                        captureSelectedArea(captureX, captureY, captureWidth, captureHeight);
                    }).start();
                }
            });

            Scene scene = new Scene(root, screenWidth, screenHeight);
            scene.setFill(Color.TRANSPARENT);
            scene.setCursor(Cursor.NONE); // We render our own custom precision double-lined crosshair!
            scene.setOnKeyPressed(e -> {
                if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                    overlayStage.close();
                }
            });
            root.getChildren().add(canvas);

            overlayStage = new Stage();
            overlayStage.initStyle(StageStyle.TRANSPARENT);
            overlayStage.setAlwaysOnTop(true);
            overlayStage.setScene(scene);
            overlayStage.setX(primaryScreen.getMinX());
            overlayStage.setY(primaryScreen.getMinY());
            overlayStage.setWidth(screenWidth);
            overlayStage.setHeight(screenHeight);
            overlayStage.show();
            overlayStage.requestFocus();
        });
    }

    private void drawRichOverlay(GraphicsContext gc, double screenW, double screenH, double selX, double selY, double selW, double selH) {
        gc.clearRect(0, 0, screenW, screenH);

        // 1. Semi-transparent dark backdrop
        gc.setFill(Color.rgb(8, 12, 20, 0.48));
        gc.fillRect(0, 0, screenW, screenH);

        // 2. If user is dragging a selection box, render neon cyan glow + corner handles + "Snip Area Selected" pill
        if (isDragging && selW > 2 && selH > 2) {
            // Clear the selected region so underlying code/content is crystal clear
            gc.clearRect(selX, selY, selW, selH);

            // Subtle warm/cyan inner tint
            gc.setFill(Color.rgb(34, 211, 238, 0.04));
            gc.fillRect(selX, selY, selW, selH);

            // Multi-layered Neon Cyan Glow around selection box
            gc.setStroke(Color.rgb(6, 182, 212, 0.18));
            gc.setLineWidth(14);
            gc.strokeRoundRect(selX, selY, selW, selH, 4, 4);

            gc.setStroke(Color.rgb(34, 211, 238, 0.42));
            gc.setLineWidth(6);
            gc.strokeRoundRect(selX, selY, selW, selH, 4, 4);

            gc.setStroke(Color.rgb(103, 232, 249, 1.0));
            gc.setLineWidth(2.4);
            gc.strokeRect(selX, selY, selW, selH);

            // 4 Neon Cyan Square Corner Handles (Top-Left, Top-Right, Bottom-Left, Bottom-Right)
            double handleSize = 10;
            double half = handleSize / 2.0;
            double[][] corners = {
                {selX - half, selY - half},
                {selX + selW - half, selY - half},
                {selX - half, selY + selH - half},
                {selX + selW - half, selY + selH - half}
            };
            for (double[] c : corners) {
                gc.setFill(Color.rgb(15, 23, 42, 0.95));
                gc.fillRect(c[0], c[1], handleSize, handleSize);
                gc.setStroke(Color.rgb(103, 232, 249, 1.0));
                gc.setLineWidth(2.0);
                gc.strokeRect(c[0], c[1], handleSize, handleSize);
            }

            // Floating "[ Snip Area Selected ]" Pill Badge at Top-Right of Selection Box
            drawSnipAreaSelectedBadge(gc, screenW, selX, selY, selW);
        }

        // 3. Bottom-Right subtle 4-point Gemini Sparkle Watermark
        drawSparkleWatermark(gc, screenW - 78, screenH - 110, 26);

        // 4. Bottom-Center Floating Keycap HUD: [ Ctrl + Shift + Space ]
        drawHotkeyHudPill(gc, screenW, screenH);

        // 5. Custom Double-Lined Precision Crosshair at Mouse Cursor
        if (hoverX >= 0 && hoverY >= 0) {
            drawPrecisionCrosshair(gc, hoverX, hoverY);
        }
    }

    private void drawSnipAreaSelectedBadge(GraphicsContext gc, double screenW, double selX, double selY, double selW) {
        double badgeW = 178;
        double badgeH = 38;
        double badgeX = selX + selW + 14;
        double badgeY = Math.max(12, selY - 2);

        // If near right edge of screen, position above top-right corner of selection
        if (badgeX + badgeW > screenW - 12) {
            badgeX = Math.max(12, selX + selW - badgeW);
            badgeY = Math.max(12, selY - badgeH - 12);
        }

        // Outer neon cyan glow
        gc.setStroke(Color.rgb(34, 211, 238, 0.32));
        gc.setLineWidth(6);
        gc.strokeRoundRect(badgeX, badgeY, badgeW, badgeH, 20, 20);

        // Dark glass pill body
        gc.setFill(Color.rgb(17, 24, 39, 0.92));
        gc.fillRoundRect(badgeX, badgeY, badgeW, badgeH, 20, 20);

        // Bright cyan border
        gc.setStroke(Color.rgb(56, 189, 248, 0.95));
        gc.setLineWidth(1.8);
        gc.strokeRoundRect(badgeX, badgeY, badgeW, badgeH, 20, 20);

        // Crop / Snip icon symbol
        double iconX = badgeX + 15;
        double iconY = badgeY + 12;
        gc.setStroke(Color.rgb(56, 189, 248, 1.0));
        gc.setLineWidth(1.8);
        gc.strokeRect(iconX + 2, iconY + 2, 10, 10);
        gc.strokeLine(iconX, iconY + 2, iconX + 14, iconY + 2);
        gc.strokeLine(iconX + 2, iconY, iconX + 2, iconY + 14);

        // Text: "Snip Area Selected"
        gc.setFill(Color.rgb(241, 245, 249));
        gc.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 13.5));
        gc.fillText("Snip Area Selected", badgeX + 38, badgeY + 24);
    }

    private void drawHotkeyHudPill(GraphicsContext gc, double screenW, double screenH) {
        double hudW = 310;
        double hudH = 62;
        double hudX = (screenW - hudW) / 2.0;
        double hudY = screenH - 120;

        // Soft outer shadow glow
        gc.setFill(Color.rgb(0, 0, 0, 0.45));
        gc.fillRoundRect(hudX - 2, hudY + 3, hudW + 4, hudH + 2, 18, 18);

        // Translucent dark slate container
        gc.setFill(Color.rgb(24, 29, 39, 0.92));
        gc.fillRoundRect(hudX, hudY, hudW, hudH, 16, 16);

        // Subtle metallic/cyan border
        gc.setStroke(Color.rgb(100, 116, 139, 0.55));
        gc.setLineWidth(1.5);
        gc.strokeRoundRect(hudX, hudY, hudW, hudH, 16, 16);

        // Draw individual keycaps: [Ctrl] + [Shift] + [Space]
        drawKeycap(gc, hudX + 14, hudY + 11, 66, 40, "Ctrl");
        gc.setFill(Color.rgb(203, 213, 225));
        gc.setFont(Font.font("Segoe UI", FontWeight.BOLD, 18));
        gc.fillText("+", hudX + 88, hudY + 37);

        drawKeycap(gc, hudX + 108, hudY + 11, 74, 40, "Shift");
        gc.setFill(Color.rgb(203, 213, 225));
        gc.fillText("+", hudX + 190, hudY + 37);

        drawKeycap(gc, hudX + 210, hudY + 11, 86, 40, "Space");
    }

    private void drawKeycap(GraphicsContext gc, double x, double y, double w, double h, String label) {
        gc.setFill(Color.rgb(38, 45, 58, 0.95));
        gc.fillRoundRect(x, y, w, h, 10, 10);

        gc.setStroke(Color.rgb(71, 85, 105, 0.8));
        gc.setLineWidth(1.2);
        gc.strokeRoundRect(x, y, w, h, 10, 10);

        gc.setFill(Color.rgb(248, 250, 252));
        gc.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 17));
        double textOffset = (w - (label.length() * 9.5)) / 2.0;
        gc.fillText(label, x + Math.max(10, textOffset), y + 26);
    }

    private void drawPrecisionCrosshair(GraphicsContext gc, double cx, double cy) {
        double arm = 14;
        double barThickness = 4;

        // Dark outer outline
        gc.setFill(Color.rgb(15, 23, 42, 0.9));
        gc.fillRect(cx - arm - 1, cy - barThickness / 2 - 1, arm * 2 + 2, barThickness + 2);
        gc.fillRect(cx - barThickness / 2 - 1, cy - arm - 1, barThickness + 2, arm * 2 + 2);

        // Crisp light inner crosshair border
        gc.setStroke(Color.rgb(226, 232, 240, 0.95));
        gc.setLineWidth(1.3);
        gc.strokeRect(cx - arm, cy - barThickness / 2, arm * 2, barThickness);
        gc.strokeRect(cx - barThickness / 2, cy - arm, barThickness, arm * 2);
    }

    private void drawSparkleWatermark(GraphicsContext gc, double cx, double cy, double r) {
        gc.setFill(Color.rgb(148, 163, 184, 0.32));
        double[] xPoints = {cx, cx + r * 0.28, cx + r, cx + r * 0.28, cx, cx - r * 0.28, cx - r, cx - r * 0.28};
        double[] yPoints = {cy - r, cy - r * 0.28, cy, cy + r * 0.28, cy + r, cy + r * 0.28, cy, cy - r * 0.28};
        gc.fillPolygon(xPoints, yPoints, 8);
    }

    private void captureSelectedArea(int x, int y, int width, int height) {
        try {
            Robot robot = new Robot();
            Rectangle area = new Rectangle(x, y, width, height);
            BufferedImage screenCapture = robot.createScreenCapture(area);

            // 1. Auto-Copy directly to Windows OS System Clipboard
            try {
                java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new TransferableImage(screenCapture), null);
            } catch (Exception clipEx) {
                clipEx.printStackTrace();
            }

            // 2. Auto-Archive to Pictures/SnipTutor folder with timestamp
            String userHome = System.getProperty("user.home");
            File snipDir = new File(userHome, "Pictures/SnipTutor");
            if (!snipDir.exists()) {
                snipDir.mkdirs();
            }

            String timestamp = new java.text.SimpleDateFormat("yyyyMMdd_HHmmss").format(new java.util.Date());
            File archivedFile = new File(snipDir, "Snip_" + timestamp + ".png");
            ImageIO.write(screenCapture, "png", archivedFile);

            // 3. Also update active screenshot.png for local temp reference
            File activeFile = new File("screenshot.png");
            ImageIO.write(screenCapture, "png", activeFile);

            if (onCaptureCallback != null) {
                Platform.runLater(() -> onCaptureCallback.accept(archivedFile));
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }
}

// Helper class to transfer images directly to Windows OS Clipboard
class TransferableImage implements java.awt.datatransfer.Transferable {
    private final java.awt.Image image;

    public TransferableImage(java.awt.Image image) {
        this.image = image;
    }

    @Override
    public java.awt.datatransfer.DataFlavor[] getTransferDataFlavors() {
        return new java.awt.datatransfer.DataFlavor[]{java.awt.datatransfer.DataFlavor.imageFlavor};
    }

    @Override
    public boolean isDataFlavorSupported(java.awt.datatransfer.DataFlavor flavor) {
        return java.awt.datatransfer.DataFlavor.imageFlavor.equals(flavor);
    }

    @Override
    public Object getTransferData(java.awt.datatransfer.DataFlavor flavor) throws java.awt.datatransfer.UnsupportedFlavorException {
        if (!isDataFlavorSupported(flavor)) {
            throw new java.awt.datatransfer.UnsupportedFlavorException(flavor);
        }
        return image;
    }
}
