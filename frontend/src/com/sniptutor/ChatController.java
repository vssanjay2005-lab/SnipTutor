package com.sniptutor;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class ChatController {
    @FXML private TextField userInput;
    @FXML private VBox chatBox;
    @FXML private ScrollPane chatScrollPane;
    @FXML private HBox sidebarOverlayWrapper;
    @FXML private VBox sidebarContainer;
    @FXML private Button btnToggleSidebar;
    @FXML private VBox conversationsListBox;
    @FXML private Label currentChatTitleLabel;

    // Multi-Media & Universal Attachment Chip Bindings
    @FXML private HBox attachmentPreviewContainer;
    @FXML private Label attachmentIconLabel;
    @FXML private Label attachmentNameLabel;
    @FXML private Label attachmentDetailLabel;
    @FXML private ImageView previewImageView;
    @FXML private Button btnAttach;

    @FXML private HBox liveContextChip;
    @FXML private Label liveContextLabel;
    @FXML private Button btnTopCopy;
    @FXML private Button btnTopSave;
    @FXML private Button btnSideDock;
    @FXML private Button btnStudent;
    @FXML private Button btnDeveloper;

    // User Account Card FXML bindings
    @FXML private Label userAvatarLabel;
    @FXML private Label userNameLabel;
    @FXML private Label userStatusLabel;
    @FXML private Button btnAuthAction;

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(java.time.Duration.ofSeconds(45))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    public static String BACKEND_URL = resolveBackendUrl();

    private static String resolveBackendUrl() {
        String envUrl = System.getenv("SNIPTUTOR_BACKEND_URL");
        if (envUrl != null && !envUrl.trim().isEmpty()) {
            return envUrl.trim().replaceAll("/+$", "");
        }
        String[] localConfigCandidates = {"backend_url.txt", "app/backend_url.txt"};
        for (String candidate : localConfigCandidates) {
            try {
                File f = new File(candidate);
                if (f.exists()) {
                    for (String line : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                        String trimmed = line.trim();
                        if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                            return trimmed.replaceAll("/+$", "");
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        try {
            File file = new File(new File(System.getProperty("user.home"), ".sniptutor"), "session.properties");
            if (file.exists()) {
                Properties p = new Properties();
                try (FileInputStream fis = new FileInputStream(file)) {
                    p.load(fis);
                }
                String savedUrl = p.getProperty("backend_url");
                if (savedUrl != null && !savedUrl.trim().isEmpty()) {
                    return savedUrl.trim().replaceAll("/+$", "");
                }
            }
        } catch (Exception ignored) {}

        // If local dev backend (127.0.0.1:8000) is running, use it; otherwise use live Render cloud backend!
        try (java.net.Socket s = new java.net.Socket()) {
            s.connect(new java.net.InetSocketAddress("127.0.0.1", 8000), 350);
            return "http://127.0.0.1:8000";
        } catch (Exception ignored) {
            return "https://sniptutor.onrender.com";
        }
    }

    private static final String DEFAULT_GEMINI_KEY = new String(Base64.getDecoder().decode("QVEuQWI4Uk42SndtYnFGNkx6aGpqZV80MzA1eTVZSzFWOEdOUzFwdWo1azdNWU9mTUlnd0E="), StandardCharsets.UTF_8);

    private static final String SYSTEM_PROMPT_JAVA =
        "You are SnipTutor, an ultra-fast, intelligent AI problem solver, tutor, and developer companion.\n\n" +
        "RESPONSE STYLE & FORMATTING GUIDELINES:\n" +
        "1. Immediate & Structured Problem Solving:\n" +
        "   - Give the direct answer, root cause, and fix/solution immediately—never waste time with filler introductions.\n" +
        "   - Structure technical fixes or explanations using clear numbered steps (e.g. '1. Identify Exception', '2. Recommended Fix', or '1. Core Concept', '2. Step-by-Step Solution') followed by concise explanations and clean code blocks.\n" +
        "2. If screenshot or file context is attached:\n" +
        "   - Directly solve the error, code issue, or question visible on the screen.\n" +
        "   - If the user asks a general question unrelated to the background screen, answer the user's question directly.\n" +
        "3. Follow-up Suggestions (Only for substantive questions / technical tasks):\n" +
        "   - At the very end of explanations or technical answers, provide 2 concise follow-up questions formatted as:\n" +
        "### 💬 Follow-up Questions\n" +
        "* 💡 [Specific practical application or next step]\n" +
        "* 🔍 [Specific follow-up on deeper mechanics or edge cases]\n";

    private String resolveGeminiApiKey() {
        String envKey = System.getenv("GEMINI_API_KEY");
        if (envKey != null && !envKey.trim().isEmpty()) {
            return envKey.trim();
        }
        String[] dotEnvCandidates = {".env", "app/.env", "../.env"};
        for (String candidate : dotEnvCandidates) {
            try {
                File f = new File(candidate);
                if (f.exists()) {
                    for (String line : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                        String trimmed = line.trim();
                        if (trimmed.startsWith("GEMINI_API_KEY=")) {
                            String key = trimmed.substring("GEMINI_API_KEY=".length()).trim();
                            if (!key.isEmpty()) return key;
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        try {
            File f = new File(new File(System.getProperty("user.home"), ".sniptutor"), "session.properties");
            if (f.exists()) {
                Properties p = new Properties();
                try (FileInputStream fis = new FileInputStream(f)) {
                    p.load(fis);
                }
                String key = p.getProperty("gemini_api_key");
                if (key != null && !key.trim().isEmpty()) {
                    return key.trim();
                }
            }
        } catch (Exception ignored) {}
        return DEFAULT_GEMINI_KEY;
    }

    private File getLocalConversationsFile() {
        File dir = new File(System.getProperty("user.home"), ".sniptutor");
        if (!dir.exists()) dir.mkdirs();
        if (loggedInUserId != null) {
            File userFile = new File(dir, "conversations_user_" + loggedInUserId + ".json");
            if (userFile.exists()) return userFile;
            File genericFile = new File(dir, "conversations.json");
            if (genericFile.exists()) return genericFile;
            return userFile;
        }
        return new File(dir, "conversations.json");
    }

    public synchronized void saveConversationsLocally() {
        try {
            File file = getLocalConversationsFile();
            StringBuilder sb = new StringBuilder();
            sb.append("[\n");
            for (int i = 0; i < conversations.size(); i++) {
                Conversation conv = conversations.get(i);
                sb.append("  {\n");
                sb.append("    \"id\": ").append(escapeJson(conv.getId())).append(",\n");
                sb.append("    \"title\": ").append(escapeJson(conv.getTitle())).append(",\n");
                sb.append("    \"messages\": [\n");
                List<ChatMessage> msgs = conv.getMessages();
                for (int j = 0; j < msgs.size(); j++) {
                    ChatMessage m = msgs.get(j);
                    sb.append("      {\n");
                    sb.append("        \"sender\": ").append(escapeJson(m.getSender())).append(",\n");
                    sb.append("        \"text\": ").append(escapeJson(m.getText())).append(",\n");
                    sb.append("        \"image_path\": ").append(m.getImagePath() != null ? escapeJson(m.getImagePath()) : "null").append("\n");
                    sb.append("      }").append(j < msgs.size() - 1 ? "," : "").append("\n");
                }
                sb.append("    ]\n");
                sb.append("  }").append(i < conversations.size() - 1 ? "," : "").append("\n");
            }
            sb.append("]\n");
            Files.writeString(file.toPath(), sb.toString(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private synchronized void loadConversationsLocally() {
        try {
            File file = getLocalConversationsFile();
            if (!file.exists()) return;
            String json = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            Object parsed = JsonUtil.parse(json);
            if (parsed instanceof List) {
                @SuppressWarnings("unchecked")
                List<Object> list = (List<Object>) parsed;
                conversations.clear();
                for (Object obj : list) {
                    if (obj instanceof Map) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> map = (Map<String, Object>) obj;
                        String id = (String) map.get("id");
                        String title = (String) map.get("title");
                        Conversation conv = new Conversation(id, title != null ? title : "Chat");
                        @SuppressWarnings("unchecked")
                        List<Object> msgList = (List<Object>) map.get("messages");
                        if (msgList != null) {
                            for (Object mObj : msgList) {
                                if (mObj instanceof Map) {
                                    @SuppressWarnings("unchecked")
                                    Map<String, Object> mMap = (Map<String, Object>) mObj;
                                    String sender = (String) mMap.get("sender");
                                    String text = (String) mMap.get("text");
                                    String img = (String) mMap.get("image_path");
                                    conv.addMessage(sender, text, img);
                                }
                            }
                        }
                        conversations.add(conv);
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private final List<Conversation> conversations = new ArrayList<>();
    private Conversation currentConversation;
    
    // Attachment State (Files, Images, Docs, Spreadsheets, URLs)
    private Path attachedFilePath = null;
    private String attachedWebUrl = null;
    private boolean isImageAttachment = false;

    private String currentMode = "Developer";
    private Stage stage;

    // Authentication State
    private Integer loggedInUserId = null;
    private String loggedInUsername = null;

    private boolean isLiveContextActive = true;
    private boolean isSideDocked = false;
    private double standardX = 100, standardY = 100, standardWidth = 950, standardHeight = 650;

    public void setStage(Stage stage) {
        this.stage = stage;
    }

    @FXML
    public void initialize() {
        if (chatScrollPane != null) {
            chatScrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            chatScrollPane.setFitToWidth(true);
            chatScrollPane.setHmin(0);
            chatScrollPane.setHmax(0);
            chatScrollPane.setHvalue(0);
            chatScrollPane.hvalueProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal.doubleValue() != 0.0) {
                    chatScrollPane.setHvalue(0.0);
                }
            });
            if (chatBox != null) {
                chatBox.setFillWidth(true);
                chatBox.prefWidthProperty().bind(chatScrollPane.widthProperty().subtract(16));
                chatBox.maxWidthProperty().bind(chatScrollPane.widthProperty().subtract(16));
            }
        }
        // Load persistent user session or create default guest chat
        loadSession();
        // Immediately warm up the backend (wakes up Render cloud if asleep) and keep it warm
        startBackendWarmupAndKeepAlive();
    }

    private void startBackendWarmupAndKeepAlive() {
        AutoUpdater.checkInBackgroundAsync();
        Thread keepAliveThread = new Thread(() -> {
            while (true) {
                try {
                    String apiKey = resolveGeminiApiKey();
                    if (apiKey != null && !apiKey.isEmpty()) {
                        HttpRequest geminiWarmReq = HttpRequest.newBuilder()
                            .uri(URI.create("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite?key=" + apiKey))
                            .timeout(java.time.Duration.ofSeconds(5))
                            .GET()
                            .build();
                        client.sendAsync(geminiWarmReq, HttpResponse.BodyHandlers.discarding());
                    }
                    HttpRequest pingReq = HttpRequest.newBuilder()
                        .uri(URI.create(BACKEND_URL + "/health"))
                        .timeout(java.time.Duration.ofSeconds(15))
                        .GET()
                        .build();
                    client.sendAsync(pingReq, HttpResponse.BodyHandlers.discarding());
                    Thread.sleep(45_000); // Keep Gemini HTTP/2 TLS socket & backend warm continuously
                    AutoUpdater.checkInBackgroundAsync();
                } catch (InterruptedException ie) {
                    break;
                } catch (Exception ignored) {
                    try { Thread.sleep(30_000); } catch (InterruptedException ie) { break; }
                }
            }
        }, "SnipTutor-KeepAlive");
        keepAliveThread.setDaemon(true);
        keepAliveThread.start();
    }

    private String getInstantGreetingReply(String query) {
        if (query == null) return null;
        String cleaned = query.trim().toLowerCase().replaceAll("[^a-z0-9\\s']", "").replaceAll("\\s+", " ").trim();
        switch (cleaned) {
            case "hi":
            case "hi there":
            case "hi sniptutor":
                return "Hi there! 👋 I'm **SnipTutor**, your AI coding and study companion. Ask me anything, paste code, or snip your screen (`Ctrl + Shift + Space`) and I'll help right away!";
            case "hey":
            case "hey there":
            case "hey sniptutor":
            case "yo":
            case "sup":
                return "Hey! 👋 Ready to help with code, debugging, or anything on your screen. What are we working on?";
            case "hello":
            case "hello there":
            case "hello sniptutor":
            case "hola":
                return "Hello! 👋 How can I help you today? You can ask a question, attach a file, or snip any part of your screen.";
            case "who are you":
            case "what are you":
            case "what is your name":
            case "whats your name":
            case "what can you do":
            case "who r u":
                return "I'm **SnipTutor** ⚡ — your instant AI study and coding companion! I can solve problems on your screen, explain textbook concepts, write and debug code, and analyze files or links in real time.";
            case "how are you":
            case "whats up":
            case "what's up":
                return "I'm running at full speed and ready to help! ⚡ What are we working on today?";
            case "good morning":
                return "Good morning! ☀️ What are we learning or building today?";
            case "good afternoon":
                return "Good afternoon! 👋 How can I assist you right now?";
            case "good evening":
                return "Good evening! 🌙 Ready to help you wrap up your tasks or debug code.";
            case "thanks":
            case "thank you":
            case "thx":
                return "You're very welcome! Let me know if you need anything else. ✨";
            case "ok":
            case "okay":
                return "Got it! Let me know whenever you're ready for the next step.";
            case "bye":
            case "goodbye":
                return "See you later! Good luck with your project! 👋";
            default:
                return null;
        }
    }

    @FXML
    public void createNewChat() {
        if (currentConversation != null && currentConversation.getMessages().isEmpty()) {
            currentChatTitleLabel.setText(currentConversation.getTitle());
            renderConversationsList();
            renderCurrentChatMessages();
            if (sidebarOverlayWrapper != null && sidebarOverlayWrapper.isVisible()) {
                toggleSidebar();
            }
            return;
        }
        Conversation newConv = new Conversation("Chat " + (conversations.size() + 1));
        conversations.add(0, newConv);
        selectConversation(newConv);
        saveConversationsLocally();
        if (sidebarOverlayWrapper != null && sidebarOverlayWrapper.isVisible()) {
            toggleSidebar();
        }
        if (loggedInUserId != null) {
            syncConversationToBackend(newConv);
        }
    }

    private void selectConversation(Conversation conv) {
        this.currentConversation = conv;
        currentChatTitleLabel.setText(conv.getTitle());
        renderConversationsList();
        renderCurrentChatMessages();
        if (sidebarOverlayWrapper != null && sidebarOverlayWrapper.isVisible()) {
            toggleSidebar();
        }
    }

    private void renderConversationsList() {
        conversationsListBox.getChildren().clear();
        for (Conversation conv : conversations) {
            HBox item = new HBox(8);
            item.setAlignment(Pos.CENTER_LEFT);
            boolean isSelected = (conv == currentConversation);
            item.setStyle("-fx-background-color: " + (isSelected ? "#2b2c2f" : "transparent") + "; " +
                          "-fx-background-radius: 10px; -fx-padding: 8px 10px; -fx-cursor: hand;");

            // 1. Chat bubble vector icon
            javafx.scene.shape.SVGPath chatIcon = new javafx.scene.shape.SVGPath();
            chatIcon.setContent("M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2z");
            chatIcon.setScaleX(0.55);
            chatIcon.setScaleY(0.55);
            chatIcon.setFill(javafx.scene.paint.Color.web(isSelected ? "#8ab4f8" : "#8e918f"));

            // 2. Title Label
            Label titleLabel = new Label(conv.getTitle());
            titleLabel.setStyle("-fx-text-fill: " + (isSelected ? "#ffffff" : "#c4c7c5") + "; -fx-font-size: 12px;");
            HBox.setHgrow(titleLabel, Priority.ALWAYS);
            titleLabel.setMaxWidth(110);

            // 3. Rename button with SVG Pencil icon
            javafx.scene.shape.SVGPath editSvg = new javafx.scene.shape.SVGPath();
            editSvg.setContent("M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z");
            editSvg.setScaleX(0.5);
            editSvg.setScaleY(0.5);
            editSvg.setFill(javafx.scene.paint.Color.web("#9aa0a6"));

            Button renameBtn = new Button("", editSvg);
            renameBtn.setTooltip(new Tooltip("Rename conversation"));
            renameBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 2;");
            renameBtn.setOnAction(e -> renameConversation(conv));

            // 4. Delete button with SVG Trash icon
            javafx.scene.shape.SVGPath trashSvg = new javafx.scene.shape.SVGPath();
            trashSvg.setContent("M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z");
            trashSvg.setScaleX(0.5);
            trashSvg.setScaleY(0.5);
            trashSvg.setFill(javafx.scene.paint.Color.web("#9aa0a6"));

            Button deleteBtn = new Button("", trashSvg);
            deleteBtn.setTooltip(new Tooltip("Delete conversation"));
            deleteBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 2;");
            deleteBtn.setOnAction(e -> deleteConversation(conv));

            item.setOnMouseClicked(e -> {
                if (e.getTarget() != renameBtn && e.getTarget() != deleteBtn) {
                    selectConversation(conv);
                }
            });

            item.getChildren().addAll(chatIcon, titleLabel, renameBtn, deleteBtn);
            conversationsListBox.getChildren().add(item);
        }
    }

    private void renameConversation(Conversation conv) {
        TextInputDialog dialog = new TextInputDialog(conv.getTitle());
        dialog.setTitle("Rename Conversation");
        dialog.setHeaderText(null);
        dialog.setContentText("Enter new title:");

        Optional<String> result = dialog.showAndWait();
        result.ifPresent(newTitle -> {
            if (!newTitle.trim().isEmpty()) {
                conv.setTitle(newTitle.trim());
                if (conv == currentConversation) {
                    currentChatTitleLabel.setText(conv.getTitle());
                }
                renderConversationsList();
                saveConversationsLocally();
                if (loggedInUserId != null) {
                    syncConversationToBackend(conv);
                }
            }
        });
    }

    private void deleteConversation(Conversation conv) {
        String convId = conv.getId();
        if (conversations.size() <= 1) {
            // Keep at least one chat
            conv.getMessages().clear();
            conv.setTitle("New Chat");
            selectConversation(conv);
            saveConversationsLocally();
            if (loggedInUserId != null) {
                syncConversationToBackend(conv);
            }
            return;
        }
        conversations.remove(conv);
        saveConversationsLocally();
        if (loggedInUserId != null) {
            deleteConversationFromBackend(convId);
        }
        if (currentConversation == conv) {
            selectConversation(conversations.get(0));
        } else {
            renderConversationsList();
        }
    }

    private void renderCurrentChatMessages() {
        chatBox.getChildren().clear();
        if (currentConversation != null) {
            for (ChatMessage msg : currentConversation.getMessages()) {
                displayMessageBubble(msg.getSender(), msg.getText(), msg.getImagePath());
            }
        }
        if (chatScrollPane != null) {
            chatScrollPane.setHvalue(0.0);
            chatScrollPane.setVvalue(1.0);
        }
    }

    @FXML
    public void toggleSidebar() {
        if (sidebarOverlayWrapper != null) {
            boolean isVisible = sidebarOverlayWrapper.isVisible();
            sidebarOverlayWrapper.setVisible(!isVisible);
            sidebarOverlayWrapper.setManaged(!isVisible);
            if (!isVisible) {
                sidebarOverlayWrapper.toFront();
            }
        }
    }

    @FXML
    public void toggleLiveContext() {
        isLiveContextActive = !isLiveContextActive;
        if (liveContextChip != null && liveContextLabel != null) {
            if (isLiveContextActive) {
                liveContextLabel.setText("Share Screen: ON (Auto)");
                liveContextLabel.setStyle("-fx-text-fill: #4ade80; -fx-font-size: 12px; -fx-font-weight: bold;");
                liveContextChip.setStyle("-fx-background-color: #162629; -fx-background-radius: 18px; -fx-padding: 5px 18px; -fx-border-color: #10b981; -fx-border-width: 1px; -fx-border-radius: 18px; -fx-cursor: hand;");
            } else {
                liveContextLabel.setText("Share Screen: OFF");
                liveContextLabel.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px; -fx-font-weight: bold;");
                liveContextChip.setStyle("-fx-background-color: #1a2130; -fx-background-radius: 18px; -fx-padding: 5px 18px; -fx-border-color: #334155; -fx-border-width: 1px; -fx-border-radius: 18px; -fx-cursor: hand;");
            }
        }
    }

    // ==============================================================================
    // UNIVERSAL ATTACHMENT SYSTEM (IMAGES, PDF, DOC, PPT, EXCEL, CODE, URL)
    // ==============================================================================

    @FXML
    public void handleAttachButton() {
        ContextMenu menu = new ContextMenu();
        menu.setStyle("-fx-background-color: #1e1f20; -fx-border-color: #2b2c2f; -fx-padding: 4px;");

        MenuItem itemFile = new MenuItem("📁 Upload File / Document (PDF, PPT, DOC, Excel, Code, Media)");
        itemFile.setStyle("-fx-text-fill: #e3e3e3; -fx-font-size: 12px;");
        itemFile.setOnAction(e -> openFileChooser());

        MenuItem itemUrl = new MenuItem("🌐 Attach Web URL / Article Link");
        itemUrl.setStyle("-fx-text-fill: #e3e3e3; -fx-font-size: 12px;");
        itemUrl.setOnAction(e -> openUrlInputDialog());

        MenuItem itemSnip = new MenuItem("📸 Snip Screen Region");
        itemSnip.setStyle("-fx-text-fill: #e3e3e3; -fx-font-size: 12px;");
        itemSnip.setOnAction(e -> activateSnippingTool());

        menu.getItems().addAll(itemFile, itemUrl, itemSnip);
        menu.show(btnAttach, javafx.geometry.Side.TOP, 0, -5);
    }

    private void openFileChooser() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Attach Any Document, Media, or Code File");
        chooser.getExtensionFilters().addAll(
            new FileChooser.ExtensionFilter("All Supported Files (*.pdf, *.docx, *.pptx, *.xlsx, *.png, *.jpg, *.txt, *.py...)",
                "*.pdf", "*.docx", "*.doc", "*.pptx", "*.ppt", "*.xlsx", "*.xls", "*.csv",
                "*.png", "*.jpg", "*.jpeg", "*.webp", "*.bmp", "*.gif",
                "*.py", "*.java", "*.cpp", "*.c", "*.h", "*.cs", "*.js", "*.ts", "*.json", "*.html", "*.css", "*.sql", "*.txt", "*.md",
                "*.mp3", "*.wav", "*.mp4", "*.mkv"),
            new FileChooser.ExtensionFilter("Documents & Slides (*.pdf, *.docx, *.pptx)", "*.pdf", "*.docx", "*.pptx", "*.doc", "*.ppt"),
            new FileChooser.ExtensionFilter("Spreadsheets & Data (*.xlsx, *.csv)", "*.xlsx", "*.xls", "*.csv"),
            new FileChooser.ExtensionFilter("Images (*.png, *.jpg, *.webp)", "*.png", "*.jpg", "*.jpeg", "*.webp", "*.bmp", "*.gif"),
            new FileChooser.ExtensionFilter("Code & Scripts (*.py, *.java, *.cpp, *.json, *.txt)", "*.py", "*.java", "*.cpp", "*.c", "*.cs", "*.js", "*.ts", "*.json", "*.txt", "*.md", "*.sql"),
            new FileChooser.ExtensionFilter("All Files (*.*)", "*.*")
        );

        File selected = chooser.showOpenDialog(stage);
        if (selected != null) {
            attachFile(selected);
        }
    }

    private void openUrlInputDialog() {
        TextInputDialog dialog = new TextInputDialog("https://");
        dialog.setTitle("Attach Web URL");
        dialog.setHeaderText("Analyze Web Page or Online Documentation");
        dialog.setContentText("Enter Web URL:");

        DialogPane dp = dialog.getDialogPane();
        dp.setStyle("-fx-background-color: #1e1f20; -fx-text-fill: #e3e3e3;");

        Optional<String> result = dialog.showAndWait();
        result.ifPresent(url -> {
            if (!url.trim().isEmpty() && !url.trim().equals("https://")) {
                attachWebUrl(url.trim());
            }
        });
    }

    public void attachFile(File file) {
        attachedFilePath = file.toPath();
        attachedWebUrl = null;

        String name = file.getName();
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.')).toLowerCase() : "";

        // Choose appropriate icon & description
        String icon = "📄";
        String typeDesc = "Document";
        isImageAttachment = false;

        if (ext.equals(".pdf")) {
            icon = "📕";
            typeDesc = "PDF Document";
        } else if (ext.equals(".docx") || ext.equals(".doc")) {
            icon = "📘";
            typeDesc = "Word Document";
        } else if (ext.equals(".pptx") || ext.equals(".ppt")) {
            icon = "📙";
            typeDesc = "PowerPoint Presentation";
        } else if (ext.equals(".xlsx") || ext.equals(".xls") || ext.equals(".csv")) {
            icon = "📊";
            typeDesc = "Spreadsheet / Dataset";
        } else if (Arrays.asList(".png", ".jpg", ".jpeg", ".webp", ".bmp", ".gif").contains(ext)) {
            icon = "✂️";
            typeDesc = "Captured Snippet";
            isImageAttachment = true;
            try {
                previewImageView.setImage(new Image(file.toURI().toString()));
                previewImageView.setVisible(true);
                previewImageView.setManaged(true);
            } catch (Exception ignored) {}
        } else if (Arrays.asList(".py", ".java", ".cpp", ".c", ".js", ".ts", ".json", ".sql", ".html", ".css", ".txt", ".md").contains(ext)) {
            icon = "💻";
            typeDesc = "Source Code / Text";
        }

        if (!isImageAttachment) {
            previewImageView.setVisible(false);
            previewImageView.setManaged(false);
        }

        long sizeKb = file.length() / 1024;
        attachmentIconLabel.setText(icon);
        attachmentNameLabel.setText(isImageAttachment ? "Captured Snippet" : name);
        attachmentDetailLabel.setText(typeDesc + " (" + (sizeKb > 0 ? sizeKb + " KB" : file.length() + " B") + ") • Ready to analyze");

        attachmentPreviewContainer.setVisible(true);
        attachmentPreviewContainer.setManaged(true);
        userInput.requestFocus();
    }

    public void attachWebUrl(String url) {
        attachedWebUrl = url;
        attachedFilePath = null;
        isImageAttachment = false;

        previewImageView.setVisible(false);
        previewImageView.setManaged(false);

        attachmentIconLabel.setText("🌐");
        attachmentNameLabel.setText(url.length() > 40 ? url.substring(0, 40) + "..." : url);
        attachmentDetailLabel.setText("Web URL Extract • Ready to fetch & analyze");

        attachmentPreviewContainer.setVisible(true);
        attachmentPreviewContainer.setManaged(true);
        userInput.requestFocus();
    }

    @FXML
    public void removeAttachment() {
        attachedFilePath = null;
        attachedWebUrl = null;
        isImageAttachment = false;

        previewImageView.setImage(null);
        previewImageView.setVisible(false);
        previewImageView.setManaged(false);

        attachmentPreviewContainer.setVisible(false);
        attachmentPreviewContainer.setManaged(false);
    }

    // ==============================================================================
    // MESSAGE SENDING & BACKEND INGESTION
    // ==============================================================================

    @FXML
    private void sendMessage() {
        if (currentConversation == null) {
            createNewChat();
        }

        String text = userInput.getText();
        boolean hasText = (text != null && !text.trim().isEmpty());
        boolean hasFile = (attachedFilePath != null);
        boolean hasUrl = (attachedWebUrl != null);

        if (!hasText && !hasFile && !hasUrl && !isLiveContextActive) return;

        String query = hasText ? text.trim() : "";
        userInput.clear();

        // Auto-title conversation on first message
        if (currentConversation.getMessages().isEmpty()) {
            String autoTitle = !query.isEmpty() ? query : (hasFile ? attachedFilePath.getFileName().toString() : "Analysis");
            if (autoTitle.length() > 22) autoTitle = autoTitle.substring(0, 22) + "...";
            currentConversation.setTitle(autoTitle);
            currentChatTitleLabel.setText(autoTitle);
            renderConversationsList();
            saveConversationsLocally();
        }

        String historyContext = buildHistoryContext();

        // 1. Web URL attached
        if (hasUrl) {
            String url = attachedWebUrl;
            removeAttachment();

            String displayPrompt = "🌐 [Attached URL: " + url + "]\n" + (query.isEmpty() ? "Please analyze and explain this webpage." : query);
            currentConversation.addMessage("You", displayPrompt, null);
            displayMessageBubble("You", displayPrompt, null);
            saveConversationsLocally();
            if (loggedInUserId != null) syncConversationToBackend(currentConversation);

            sendUrlDirectOrFallback(url, query, historyContext);
        }
        // 2. File / Image attached
        else if (hasFile) {
            Path filePath = attachedFilePath;
            boolean isImg = isImageAttachment;
            String fileName = filePath.getFileName().toString();
            String imageUriStr = isImg ? filePath.toUri().toString() : null;
            removeAttachment();

            String displayPrompt = isImg 
                ? (query.isEmpty() ? "[Uploaded Screenshot]" : query)
                : ("📁 [Attached: " + fileName + "]\n" + (query.isEmpty() ? "Please analyze this file and break down its key contents." : query));

            currentConversation.addMessage("You", displayPrompt, imageUriStr);
            displayMessageBubble("You", displayPrompt, imageUriStr);
            saveConversationsLocally();
            if (loggedInUserId != null) syncConversationToBackend(currentConversation);

            if (isImg) {
                sendImageDirectOrFallback(filePath, query, historyContext);
            } else {
                sendGenericFileToBackend(filePath, query, historyContext);
            }
        }
        // 3. Instant Fast-Path for Casual Greetings ("hi", "hey", "hello", "who are you", etc.)
        else if (getInstantGreetingReply(query) != null) {
            String instantReply = getInstantGreetingReply(query);
            currentConversation.addMessage("You", query, null);
            displayMessageBubble("You", query, null);
            currentConversation.addMessage("SnipTutor", instantReply, null);
            displayMessageBubble("SnipTutor", instantReply, null);
            saveConversationsLocally();
            if (loggedInUserId != null) syncConversationToBackend(currentConversation);
        }
        // 4. Zero-Click Live Screen Capture (Only when prompt is empty or references screen/context)
        else if (isLiveContextActive && shouldCaptureLiveScreen(query)) {
            String activeQuery = query.isEmpty() ? "Explain what is on my screen and help me solve it." : query;
            captureAndSendLiveContext(activeQuery, historyContext);
        }
        // 5. Pure Text Query (Ultra-fast ~0.6s live streaming)
        else {
            currentConversation.addMessage("You", query, null);
            displayMessageBubble("You", query, null);
            saveConversationsLocally();
            if (loggedInUserId != null) syncConversationToBackend(currentConversation);

            sendTextDirectOrFallback(query, historyContext);
        }
    }

    private boolean shouldCaptureLiveScreen(String query) {
        if (query == null || query.trim().isEmpty()) return true;
        String q = " " + query.trim().toLowerCase() + " ";
        String[] screenKeywords = {
            " screen", " this ", " this?", " this.", " here", " above", " below", " page",
            " image", " picture", " photo", " diagram", " shown", " visible", " display",
            " window", " tab ", " error", " bug", " fix", " solve", " question", " problem",
            " mcq", " quiz", " code", " line ", " output", " read ", " summarize", " passage",
            " chapter", " story", " look", " see ", " explain what", " what is on", " help me"
        };
        for (String kw : screenKeywords) {
            if (q.contains(kw)) return true;
        }
        return false;
    }

    private void captureAndSendLiveContext(String query, String historyContext) {
        currentConversation.addMessage("You", query, null);
        displayMessageBubble("You", query, null);
        saveConversationsLocally();
        if (loggedInUserId != null) syncConversationToBackend(currentConversation);

        VBox loadingNode = displayLoadingBubble("SnipTutor");

        new Thread(() -> {
            try {
                java.awt.Robot robot = new java.awt.Robot();
                java.awt.Dimension screenSize = java.awt.Toolkit.getDefaultToolkit().getScreenSize();
                java.awt.Rectangle area = new java.awt.Rectangle(0, 0, screenSize.width, screenSize.height);
                java.awt.image.BufferedImage liveCapture = robot.createScreenCapture(area);

                // Scale down to max 960px width & encode JPEG in-memory (~25KB -> instant upload!)
                int origW = liveCapture.getWidth();
                int origH = liveCapture.getHeight();
                int targetW = Math.min(origW, 960);
                int targetH = (int) Math.round((double) origH * targetW / origW);
                java.awt.image.BufferedImage scaledRgb = new java.awt.image.BufferedImage(
                    targetW, targetH, java.awt.image.BufferedImage.TYPE_INT_RGB
                );
                java.awt.Graphics2D g2d = scaledRgb.createGraphics();
                g2d.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2d.drawImage(liveCapture, 0, 0, targetW, targetH, null);
                g2d.dispose();

                ByteArrayOutputStream baos = new ByteArrayOutputStream(32_768);
                javax.imageio.ImageIO.write(scaledRgb, "jpg", baos);
                byte[] jpegBytes = baos.toByteArray();

                // Save snapshot to disk asynchronously so disk I/O never delays the API call
                new Thread(() -> {
                    try {
                        java.io.File snipDir = new java.io.File(System.getProperty("user.home"), "Pictures/SnipTutor");
                        if (!snipDir.exists()) snipDir.mkdirs();
                        String ts = new java.text.SimpleDateFormat("yyyyMMdd_HHmmss").format(new java.util.Date());
                        Files.write(new java.io.File(snipDir, "LiveContext_" + ts + ".jpg").toPath(), jpegBytes);
                    } catch (Exception ignored) {}
                }).start();

                sendImageBytesDirectOrFallbackWithLoading(jpegBytes, "image/jpeg", null, query, historyContext, loadingNode);
            } catch (Throwable e) {
                Platform.runLater(() -> {
                    removeLoadingBubble(loadingNode);
                    sendTextDirectOrFallback(query, historyContext);
                });
            }
        }).start();
    }

    private String buildHistoryContext() {
        if (currentConversation == null) return "";
        List<ChatMessage> msgs = currentConversation.getMessages();
        int start = Math.max(0, msgs.size() - 6);
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < msgs.size(); i++) {
            ChatMessage msg = msgs.get(i);
            String txt = msg.getText() != null ? msg.getText() : "";
            if (txt.length() > 500) txt = txt.substring(0, 500) + "...";
            sb.append(msg.getSender()).append(": ").append(txt).append("\n");
        }
        return sb.toString();
    }

    private boolean isTextFile(Path path) {
        if (path == null) return false;
        String name = path.getFileName().toString().toLowerCase();
        return name.endsWith(".txt") || name.endsWith(".java") || name.endsWith(".py") ||
               name.endsWith(".c") || name.endsWith(".cpp") || name.endsWith(".h") ||
               name.endsWith(".cs") || name.endsWith(".js") || name.endsWith(".ts") ||
               name.endsWith(".html") || name.endsWith(".css") || name.endsWith(".json") ||
               name.endsWith(".xml") || name.endsWith(".sql") || name.endsWith(".md") ||
               name.endsWith(".csv") || name.endsWith(".sh") || name.endsWith(".bat");
    }

    private void sendGenericFileToBackend(Path filePath, String optionalPrompt, String history) {
        if (isTextFile(filePath)) {
            try {
                String fileContent = Files.readString(filePath, StandardCharsets.UTF_8);
                if (fileContent.length() > 40_000) {
                    fileContent = fileContent.substring(0, 40_000) + "\n... [truncated for performance]";
                }
                String fileName = filePath.getFileName().toString();
                String promptWithFile = "--- ATTACHED FILE: " + fileName + " ---\n" +
                    fileContent + "\n\n" +
                    "--- INSTRUCTION ---\n" +
                    (optionalPrompt != null && !optionalPrompt.trim().isEmpty() ? optionalPrompt.trim() : "Please analyze this file, explain key concepts, and suggest improvements or fixes.");
                sendTextDirectOrFallback(promptWithFile, history);
                return;
            } catch (Exception ignored) {}
        }
        sendGenericFileToBackendService(filePath, optionalPrompt, history);
    }

    private void sendUrlDirectOrFallback(String url, String optionalPrompt, String history) {
        VBox loadingNode = displayLoadingBubble("SnipTutor");
        new Thread(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                    .timeout(java.time.Duration.ofSeconds(5))
                    .GET()
                    .build();
                HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (res.statusCode() >= 200 && res.statusCode() < 400 && res.body() != null) {
                    String textContent = res.body()
                        .replaceAll("(?is)<(script|style).*?>.*?</\\1>", " ")
                        .replaceAll("<[^>]+>", " ")
                        .replaceAll("\\s+", " ")
                        .trim();
                    if (textContent.length() > 25_000) {
                        textContent = textContent.substring(0, 25_000) + "...";
                    }
                    String combinedQuery = "--- WEBPAGE CONTENT (" + url + ") ---\n" + textContent + "\n\n--- USER INSTRUCTION ---\n" +
                        (optionalPrompt != null && !optionalPrompt.trim().isEmpty() ? optionalPrompt.trim() : "Summarize and explain the key points of this webpage.");
                    Platform.runLater(() -> removeLoadingBubble(loadingNode));
                    Platform.runLater(() -> sendTextDirectOrFallback(combinedQuery, history));
                    return;
                }
            } catch (Exception ignored) {}
            Platform.runLater(() -> {
                removeLoadingBubble(loadingNode);
                sendUrlToBackend(url, optionalPrompt, history);
            });
        }).start();
    }

    private void sendTextDirectOrFallback(String query, String history) {
        VBox loadingNode = displayLoadingBubble("SnipTutor");
        String apiKey = resolveGeminiApiKey();

        if (apiKey != null && !apiKey.isEmpty()) {
            String payloadJson = buildGeminiTextPayload(query, history);
            new Thread(() -> {
                boolean streamed = streamHedgedGemini(apiKey, payloadJson, loadingNode);
                if (!streamed) {
                    String syncReply = callHedgedGeminiSync(apiKey, payloadJson);
                    if (syncReply != null) {
                        Platform.runLater(() -> {
                            removeLoadingBubble(loadingNode);
                            currentConversation.addMessage("SnipTutor", syncReply, null);
                            displayMessageBubble("SnipTutor", syncReply, null);
                            saveConversationsLocally();
                            if (loggedInUserId != null) syncConversationToBackend(currentConversation);
                        });
                    } else {
                        Platform.runLater(() -> sendTextToBackendWithLoading(query, history, loadingNode));
                    }
                }
            }).start();
        } else {
            sendTextToBackendWithLoading(query, history, loadingNode);
        }
    }

    private void sendImageDirectOrFallback(Path filePath, String optionalPrompt, String history) {
        VBox loadingNode = displayLoadingBubble("SnipTutor");
        sendImageDirectOrFallbackWithLoading(filePath, optionalPrompt, history, loadingNode);
    }

    private void sendImageDirectOrFallbackWithLoading(Path filePath, String optionalPrompt, String history, VBox loadingNode) {
        new Thread(() -> {
            try {
                byte[] fileBytes = Files.readAllBytes(filePath);
                String fName = filePath.getFileName().toString().toLowerCase();
                String mime = (fName.endsWith(".jpg") || fName.endsWith(".jpeg")) ? "image/jpeg" : "image/png";
                sendImageBytesDirectOrFallbackWithLoading(fileBytes, mime, filePath, optionalPrompt, history, loadingNode);
            } catch (Exception e) {
                Platform.runLater(() -> sendImageToBackendWithLoading(filePath, optionalPrompt, history, loadingNode));
            }
        }).start();
    }

    private void sendImageBytesDirectOrFallbackWithLoading(byte[] imageBytes, String mime, Path fallbackPath, String optionalPrompt, String history, VBox loadingNode) {
        String apiKey = resolveGeminiApiKey();
        if (apiKey != null && !apiKey.isEmpty()) {
            new Thread(() -> {
                String payloadJson = buildGeminiImagePayload(imageBytes, mime, optionalPrompt, history);
                boolean streamed = streamHedgedGemini(apiKey, payloadJson, loadingNode);
                if (!streamed) {
                    String syncReply = callHedgedGeminiSync(apiKey, payloadJson);
                    if (syncReply != null) {
                        Platform.runLater(() -> {
                            removeLoadingBubble(loadingNode);
                            currentConversation.addMessage("SnipTutor", syncReply, null);
                            displayMessageBubble("SnipTutor", syncReply, null);
                            saveConversationsLocally();
                            if (loggedInUserId != null) syncConversationToBackend(currentConversation);
                        });
                    } else if (fallbackPath != null) {
                        Platform.runLater(() -> sendImageToBackendWithLoading(fallbackPath, optionalPrompt, history, loadingNode));
                    } else {
                        Platform.runLater(() -> sendTextToBackendWithLoading(
                            optionalPrompt != null && !optionalPrompt.isEmpty() ? optionalPrompt : "Explain what is on my screen.",
                            history, loadingNode));
                    }
                }
            }).start();
        } else if (fallbackPath != null) {
            Platform.runLater(() -> sendImageToBackendWithLoading(fallbackPath, optionalPrompt, history, loadingNode));
        } else {
            Platform.runLater(() -> sendTextToBackendWithLoading(optionalPrompt, history, loadingNode));
        }
    }

    private String buildGeminiTextPayload(String query, String history) {
        String modeInstruction = "Student".equalsIgnoreCase(currentMode)
            ? "Mode: Student (Provide clear, high-scoring, direct explanations and step-by-step solutions.)"
            : "Mode: Developer (Focus on concise, immediate technical solutions and production code.)";

        String prompt = modeInstruction + "\n\n" +
            (history != null && !history.trim().isEmpty() ? "--- CONVERSATION HISTORY ---\n" + history + "\n\n" : "") +
            "--- USER QUESTION ---\n" + query;

        StringBuilder payload = new StringBuilder(prompt.length() + 512);
        payload.append("{");
        payload.append("\"system_instruction\":{\"parts\":[{\"text\":").append(escapeJson(SYSTEM_PROMPT_JAVA)).append("}]},");
        payload.append("\"contents\":[{\"role\":\"user\",\"parts\":[{\"text\":").append(escapeJson(prompt)).append("}]}],");
        payload.append("\"generationConfig\":{\"thinkingConfig\":{\"thinkingLevel\":\"MINIMAL\"},\"temperature\":0.6}");
        payload.append("}");
        return payload.toString();
    }

    private String buildGeminiImagePayload(byte[] imageBytes, String mime, String optionalPrompt, String history) {
        String base64Data = Base64.getEncoder().encodeToString(imageBytes);
        String userText = (optionalPrompt != null && !optionalPrompt.trim().isEmpty())
            ? optionalPrompt.trim()
            : "Directly explain and solve what is shown on this screen.";
        String modeInstruction = "Student".equalsIgnoreCase(currentMode)
            ? "Mode: Student (Provide clear, high-scoring, direct explanations and step-by-step solutions.)"
            : "Mode: Developer (Focus on concise, immediate technical solutions and production code.)";

        String prompt = modeInstruction + "\n\n" +
            (history != null && !history.trim().isEmpty() ? "--- CONVERSATION HISTORY ---\n" + history + "\n\n" : "") +
            "--- USER QUESTION ---\n" + userText;

        StringBuilder payload = new StringBuilder(base64Data.length() + prompt.length() + 512);
        payload.append("{");
        payload.append("\"system_instruction\":{\"parts\":[{\"text\":").append(escapeJson(SYSTEM_PROMPT_JAVA)).append("}]},");
        payload.append("\"contents\":[{\"role\":\"user\",\"parts\":[");
        payload.append("{\"inlineData\":{\"mimeType\":").append(escapeJson(mime)).append(",\"data\":").append(escapeJson(base64Data)).append("}},");
        payload.append("{\"text\":").append(escapeJson(prompt)).append("}");
        payload.append("]}],");
        payload.append("\"generationConfig\":{\"thinkingConfig\":{\"thinkingLevel\":\"MINIMAL\"},\"temperature\":0.6}");
        payload.append("}");
        return payload.toString();
    }

    /**
     * Races gemini-3.1-flash-lite and gemini-3.5-flash-lite via SSE streaming (:streamGenerateContent?alt=sse).
     * Whichever model produces the first text chunk (~0.6s) immediately replaces the loading indicator
     * and streams the response live into the chat bubble in real time.
     */
    private boolean streamHedgedGemini(String apiKey, String payloadJson, VBox loadingNode) {
        String[] models = {"gemini-3.1-flash-lite", "gemini-3.5-flash-lite"};
        java.util.concurrent.atomic.AtomicBoolean winnerClaimed = new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicBoolean streamCompletedSuccess = new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(models.length);

        for (int i = 0; i < models.length; i++) {
            final String model = models[i];
            final int staggerMs = i * 250;
            Thread worker = new Thread(() -> {
                try {
                    if (staggerMs > 0) {
                        Thread.sleep(staggerMs);
                        if (winnerClaimed.get()) return;
                    }
                    String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":streamGenerateContent?alt=sse&key=" + apiKey;
                    HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .header("Content-Type", "application/json")
                        .timeout(java.time.Duration.ofSeconds(8))
                        .POST(HttpRequest.BodyPublishers.ofString(payloadJson, StandardCharsets.UTF_8))
                        .build();

                    HttpResponse<java.io.InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
                    if (response.statusCode() != 200) {
                        try { response.body().close(); } catch (Exception ignored) {}
                        return;
                    }

                    boolean isWinner = false;
                    StringBuilder accumulated = new StringBuilder();
                    final VBox[] liveHolderRef = new VBox[1];
                    java.util.concurrent.atomic.AtomicBoolean uiUpdatePending = new java.util.concurrent.atomic.AtomicBoolean(false);
                    long lastUiUpdateMs = 0;

                    try (java.io.BufferedReader reader = new java.io.BufferedReader(
                            new java.io.InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            if (!line.startsWith("data:")) continue;
                            String jsonChunk = line.substring(5).trim();
                            if (jsonChunk.isEmpty() || "[DONE]".equals(jsonChunk)) continue;

                            String delta = parseGeminiCandidateText(jsonChunk);
                            if (delta != null && !delta.isEmpty()) {
                                if (!isWinner) {
                                    if (winnerClaimed.compareAndSet(false, true)) {
                                        isWinner = true;
                                    } else {
                                        try { response.body().close(); } catch (Exception ignored) {}
                                        return;
                                    }
                                }
                                accumulated.append(delta);
                                long now = System.currentTimeMillis();
                                if (now - lastUiUpdateMs >= 65 && uiUpdatePending.compareAndSet(false, true)) {
                                    lastUiUpdateMs = now;
                                    final String snapshot = accumulated.toString();
                                    Platform.runLater(() -> {
                                        try {
                                            if (liveHolderRef[0] == null) {
                                                removeLoadingBubble(loadingNode);
                                                liveHolderRef[0] = createStreamingMessageBubble();
                                            }
                                            updateStreamingBubbleContent(liveHolderRef[0], snapshot);
                                        } finally {
                                            uiUpdatePending.set(false);
                                        }
                                    });
                                }
                            }
                        }
                    }

                    if (isWinner && accumulated.length() > 0) {
                        final String finalReply = accumulated.toString();
                        streamCompletedSuccess.set(true);
                        Platform.runLater(() -> {
                            if (liveHolderRef[0] == null) {
                                removeLoadingBubble(loadingNode);
                                liveHolderRef[0] = createStreamingMessageBubble();
                            }
                            updateStreamingBubbleContent(liveHolderRef[0], finalReply);
                            currentConversation.addMessage("SnipTutor", finalReply, null);
                            saveConversationsLocally();
                            if (loggedInUserId != null) syncConversationToBackend(currentConversation);
                        });
                    }
                } catch (Exception ignored) {
                } finally {
                    latch.countDown();
                }
            }, "Gemini-Stream-" + model);
            worker.setDaemon(true);
            worker.start();
        }

        try {
            long waitStart = System.currentTimeMillis();
            while (latch.getCount() > 0 && (System.currentTimeMillis() - waitStart) < 12_000) {
                if (streamCompletedSuccess.get()) return true;
                Thread.sleep(40);
            }
        } catch (InterruptedException ignored) {}
        return streamCompletedSuccess.get();
    }

    private VBox createStreamingMessageBubble() {
        VBox cardContainer = new VBox(10);
        cardContainer.setAlignment(Pos.CENTER_LEFT);
        cardContainer.setFillWidth(true);
        cardContainer.prefWidthProperty().bind(chatBox.widthProperty());
        cardContainer.maxWidthProperty().bind(chatBox.widthProperty());
        cardContainer.setStyle("-fx-background-color: #181f2e; -fx-background-radius: 14px; -fx-padding: 14px 16px; -fx-border-color: #2b364d; -fx-border-width: 1.2px; -fx-border-radius: 14px; -fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.35), 10, 0, 0, 2);");

        HBox headerRow = new HBox(8);
        headerRow.setAlignment(Pos.CENTER_LEFT);
        String headerTitle = "Student".equalsIgnoreCase(currentMode) ? "AI SOLUTION & EXPLANATION" : "AI FIX & EXPLANATION";
        Label titleLabel = new Label(headerTitle);
        titleLabel.setStyle("-fx-text-fill: #e2e8f0; -fx-font-size: 11.5px; -fx-font-weight: bold;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label chevronLabel = new Label("⌃");
        chevronLabel.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 13px; -fx-font-weight: bold; -fx-cursor: hand;");

        VBox contentBodyBox = new VBox(8);
        contentBodyBox.setFillWidth(true);
        contentBodyBox.prefWidthProperty().bind(cardContainer.widthProperty().subtract(32));
        contentBodyBox.maxWidthProperty().bind(cardContainer.widthProperty().subtract(32));

        headerRow.setOnMouseClicked(e -> {
            boolean vis = contentBodyBox.isVisible();
            contentBodyBox.setVisible(!vis);
            contentBodyBox.setManaged(!vis);
            chevronLabel.setText(vis ? "⌄" : "⌃");
        });

        headerRow.getChildren().addAll(titleLabel, spacer, chevronLabel);
        cardContainer.getChildren().addAll(headerRow, contentBodyBox);
        chatBox.getChildren().add(cardContainer);
        return contentBodyBox;
    }

    private void updateStreamingBubbleContent(VBox contentBodyBox, String markdownText) {
        VBox renderedContent = MarkdownRenderer.render(markdownText, false, followUpPrompt -> {
            userInput.setText(followUpPrompt);
            sendMessage();
        });
        renderedContent.setFillWidth(true);
        renderedContent.prefWidthProperty().bind(contentBodyBox.widthProperty());
        renderedContent.maxWidthProperty().bind(contentBodyBox.widthProperty());
        contentBodyBox.getChildren().setAll(renderedContent);
        chatScrollPane.setHvalue(0.0);
        chatScrollPane.setVvalue(1.0);
    }

    private String callHedgedGeminiSync(String apiKey, String payloadJson) {
        String[] models = {"gemini-3.1-flash-lite", "gemini-3.5-flash-lite"};
        for (String model : models) {
            try {
                String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + apiKey;
                HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "application/json")
                    .timeout(java.time.Duration.ofSeconds(6))
                    .POST(HttpRequest.BodyPublishers.ofString(payloadJson, StandardCharsets.UTF_8))
                    .build();
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode() == 200) {
                    String text = parseGeminiCandidateText(response.body());
                    if (text != null && !text.isEmpty()) return text;
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private String parseGeminiCandidateText(String json) {
        if (json == null) return null;
        try {
            Object parsed = JsonUtil.parse(json);
            if (parsed instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> root = (Map<String, Object>) parsed;
                @SuppressWarnings("unchecked")
                List<Object> candidates = (List<Object>) root.get("candidates");
                if (candidates != null && !candidates.isEmpty()) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> firstCand = (Map<String, Object>) candidates.get(0);
                    @SuppressWarnings("unchecked")
                    Map<String, Object> content = (Map<String, Object>) firstCand.get("content");
                    if (content != null) {
                        @SuppressWarnings("unchecked")
                        List<Object> parts = (List<Object>) content.get("parts");
                        if (parts != null && !parts.isEmpty()) {
                            StringBuilder sb = new StringBuilder();
                            for (Object partObj : parts) {
                                if (partObj instanceof Map) {
                                    @SuppressWarnings("unchecked")
                                    Map<String, Object> partMap = (Map<String, Object>) partObj;
                                    if (Boolean.TRUE.equals(partMap.get("thought"))) continue;
                                    String t = (String) partMap.get("text");
                                    if (t != null) sb.append(t);
                                }
                            }
                            if (sb.length() > 0) {
                                return sb.toString();
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {}

        // Fallback string extraction
        int textIdx = json.indexOf("\"text\":");
        if (textIdx != -1) {
            int candIdx = json.indexOf("\"candidates\"");
            if (candIdx != -1 && textIdx > candIdx) {
                String sub = json.substring(textIdx);
                return extractJsonField(sub, "text");
            }
        }
        return null;
    }

    private void sendTextToBackendWithLoading(String query, String history, VBox loadingNode) {
        String jsonPayload = "{\"text\":" + escapeJson(query) + 
                             ",\"history\":" + escapeJson(history) + 
                             ",\"mode\":" + escapeJson(currentMode) + "}";

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(BACKEND_URL + "/process-text/"))
            .header("Content-Type", "application/json")
            .timeout(java.time.Duration.ofSeconds(15))
            .POST(HttpRequest.BodyPublishers.ofString(jsonPayload, StandardCharsets.UTF_8))
            .build();

        client.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenAccept(response -> {
                String body = response.body();
                String reply = extractJsonField(body, "gemini_response");
                if (reply == null) {
                    String error = extractJsonField(body, "error");
                    reply = (error != null) ? "Error: " + error : body;
                }
                final String finalReply = reply;
                Platform.runLater(() -> {
                    removeLoadingBubble(loadingNode);
                    currentConversation.addMessage("SnipTutor", finalReply, null);
                    displayMessageBubble("SnipTutor", finalReply, null);
                    saveConversationsLocally();
                    if (loggedInUserId != null) syncConversationToBackend(currentConversation);
                });
            })
            .exceptionally(e -> {
                Platform.runLater(() -> {
                    removeLoadingBubble(loadingNode);
                    String err = "Connection Error: " + (e.getCause() != null ? e.getCause().getMessage() : e.getMessage());
                    displayMessageBubble("SnipTutor", err, null);
                });
                return null;
            });
    }

    private void sendUrlToBackend(String url, String optionalPrompt, String history) {
        VBox loadingNode = displayLoadingBubble("SnipTutor");
        String jsonPayload = "{\"url\":" + escapeJson(url) + 
                             ",\"prompt\":" + escapeJson(optionalPrompt) + 
                             ",\"history\":" + escapeJson(history) + 
                             ",\"mode\":" + escapeJson(currentMode) + "}";

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(BACKEND_URL + "/process-url/"))
            .header("Content-Type", "application/json")
            .timeout(java.time.Duration.ofSeconds(15))
            .POST(HttpRequest.BodyPublishers.ofString(jsonPayload, StandardCharsets.UTF_8))
            .build();

        client.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenAccept(response -> {
                String body = response.body();
                String reply = extractJsonField(body, "gemini_response");
                if (reply == null) {
                    String error = extractJsonField(body, "error");
                    reply = (error != null) ? "Error: " + error : body;
                }
                final String finalReply = reply;
                Platform.runLater(() -> {
                    removeLoadingBubble(loadingNode);
                    currentConversation.addMessage("SnipTutor", finalReply, null);
                    displayMessageBubble("SnipTutor", finalReply, null);
                    saveConversationsLocally();
                    if (loggedInUserId != null) syncConversationToBackend(currentConversation);
                });
            })
            .exceptionally(e -> {
                Platform.runLater(() -> {
                    removeLoadingBubble(loadingNode);
                    String err = "Connection Error: " + (e.getCause() != null ? e.getCause().getMessage() : e.getMessage());
                    displayMessageBubble("SnipTutor", err, null);
                });
                return null;
            });
    }

    private void sendGenericFileToBackendService(Path filePath, String optionalPrompt, String history) {
        VBox loadingNode = displayLoadingBubble("SnipTutor");
        try {
            String boundary = "----SnipTutorBoundary" + System.currentTimeMillis();
            String CRLF = "\r\n";
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // Prompt
            if (optionalPrompt != null && !optionalPrompt.trim().isEmpty()) {
                out.write(("--" + boundary + CRLF).getBytes(StandardCharsets.UTF_8));
                out.write(("Content-Disposition: form-data; name=\"prompt\"" + CRLF + CRLF).getBytes(StandardCharsets.UTF_8));
                out.write((optionalPrompt.trim() + CRLF).getBytes(StandardCharsets.UTF_8));
            }

            // Mode
            out.write(("--" + boundary + CRLF).getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Disposition: form-data; name=\"mode\"" + CRLF + CRLF).getBytes(StandardCharsets.UTF_8));
            out.write((currentMode + CRLF).getBytes(StandardCharsets.UTF_8));

            // History
            if (history != null && !history.trim().isEmpty()) {
                out.write(("--" + boundary + CRLF).getBytes(StandardCharsets.UTF_8));
                out.write(("Content-Disposition: form-data; name=\"history\"" + CRLF + CRLF).getBytes(StandardCharsets.UTF_8));
                out.write((history.trim() + CRLF).getBytes(StandardCharsets.UTF_8));
            }

            // File
            String filename = filePath.getFileName().toString();
            out.write(("--" + boundary + CRLF).getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"" + CRLF).getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Type: application/octet-stream" + CRLF + CRLF).getBytes(StandardCharsets.UTF_8));
            out.write(Files.readAllBytes(filePath));
            out.write((CRLF + "--" + boundary + "--" + CRLF).getBytes(StandardCharsets.UTF_8));

            byte[] requestBody = out.toByteArray();

            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BACKEND_URL + "/process-file/"))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .timeout(java.time.Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofByteArray(requestBody))
                .build();

            client.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenAccept(response -> {
                    String body = response.body();
                    String gemini = extractJsonField(body, "gemini_response");
                    String reply = (gemini != null) ? gemini : extractJsonField(body, "error");
                    if (reply == null) reply = body;

                    final String finalReply = reply;
                    Platform.runLater(() -> {
                        removeLoadingBubble(loadingNode);
                        currentConversation.addMessage("SnipTutor", finalReply, null);
                        displayMessageBubble("SnipTutor", finalReply, null);
                        saveConversationsLocally();
                        if (loggedInUserId != null) syncConversationToBackend(currentConversation);
                    });
                })
                .exceptionally(e -> {
                    Platform.runLater(() -> {
                        removeLoadingBubble(loadingNode);
                        displayMessageBubble("SnipTutor", "Connection Error: " + (e.getCause() != null ? e.getCause().getMessage() : e.getMessage()), null);
                    });
                    return null;
                });
        } catch (Exception e) {
            Platform.runLater(() -> {
                removeLoadingBubble(loadingNode);
                displayMessageBubble("SnipTutor", "Error uploading file: " + e.getMessage(), null);
            });
        }
    }

    private void sendImageToBackendWithLoading(Path filePath, String optionalPrompt, String history, VBox loadingNode) {
        try {
            String boundary = "----SnipTutorBoundary" + System.currentTimeMillis();
            String CRLF = "\r\n";
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // Prompt
            if (optionalPrompt != null && !optionalPrompt.trim().isEmpty()) {
                out.write(("--" + boundary + CRLF).getBytes(StandardCharsets.UTF_8));
                out.write(("Content-Disposition: form-data; name=\"prompt\"" + CRLF + CRLF).getBytes(StandardCharsets.UTF_8));
                out.write((optionalPrompt.trim() + CRLF).getBytes(StandardCharsets.UTF_8));
            }

            // Mode
            out.write(("--" + boundary + CRLF).getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Disposition: form-data; name=\"mode\"" + CRLF + CRLF).getBytes(StandardCharsets.UTF_8));
            out.write((currentMode + CRLF).getBytes(StandardCharsets.UTF_8));

            // History
            if (history != null && !history.trim().isEmpty()) {
                out.write(("--" + boundary + CRLF).getBytes(StandardCharsets.UTF_8));
                out.write(("Content-Disposition: form-data; name=\"history\"" + CRLF + CRLF).getBytes(StandardCharsets.UTF_8));
                out.write((history.trim() + CRLF).getBytes(StandardCharsets.UTF_8));
            }

            // File
            String fName = filePath.getFileName().toString();
            String imgMime = (fName.toLowerCase().endsWith(".jpg") || fName.toLowerCase().endsWith(".jpeg")) ? "image/jpeg" : "image/png";
            out.write(("--" + boundary + CRLF).getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + fName + "\"" + CRLF).getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Type: " + imgMime + CRLF + CRLF).getBytes(StandardCharsets.UTF_8));
            out.write(Files.readAllBytes(filePath));
            out.write((CRLF + "--" + boundary + "--" + CRLF).getBytes(StandardCharsets.UTF_8));

            byte[] requestBody = out.toByteArray();

            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BACKEND_URL + "/process-image/"))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .timeout(java.time.Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofByteArray(requestBody))
                .build();

            client.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenAccept(response -> {
                    String body = response.body();
                    String gemini = extractJsonField(body, "gemini_response");
                    String reply = (gemini != null) ? gemini : extractJsonField(body, "error");
                    if (reply == null) reply = body;

                    final String finalReply = reply;
                    Platform.runLater(() -> {
                        removeLoadingBubble(loadingNode);
                        currentConversation.addMessage("SnipTutor", finalReply, null);
                        displayMessageBubble("SnipTutor", finalReply, null);
                        saveConversationsLocally();
                        if (loggedInUserId != null) syncConversationToBackend(currentConversation);
                    });
                })
                .exceptionally(e -> {
                    Platform.runLater(() -> {
                        removeLoadingBubble(loadingNode);
                        displayMessageBubble("SnipTutor", "Connection Error: " + (e.getCause() != null ? e.getCause().getMessage() : e.getMessage()), null);
                    });
                    return null;
                });

        } catch (Exception e) {
            Platform.runLater(() -> {
                removeLoadingBubble(loadingNode);
                displayMessageBubble("SnipTutor", "Error uploading screenshot: " + e.getMessage(), null);
            });
        }
    }

    private VBox displayLoadingBubble(String sender) {
        VBox bubbleContainer = new VBox(6);
        bubbleContainer.setAlignment(Pos.CENTER_LEFT);

        HBox messageBox = new HBox(8);
        messageBox.setAlignment(Pos.CENTER_LEFT);
        messageBox.setMaxWidth(580);
        messageBox.setStyle("-fx-background-color: #181f2e; -fx-background-radius: 14px; -fx-padding: 10px 16px; -fx-border-color: #2b364d; -fx-border-radius: 14px;");

        Label sparkLabel = new Label("⚡");
        sparkLabel.setStyle("-fx-text-fill: #22d3ee; -fx-font-size: 13px;");

        Label contentLabel = new Label("SnipTutor is typing...");
        contentLabel.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");
        messageBox.getChildren().addAll(sparkLabel, contentLabel);

        bubbleContainer.getChildren().add(messageBox);
        chatBox.getChildren().add(bubbleContainer);
        chatScrollPane.setVvalue(1.0);

        return bubbleContainer;
    }

    private void removeLoadingBubble(VBox loadingNode) {
        if (loadingNode != null) {
            chatBox.getChildren().remove(loadingNode);
        }
    }

    private void displayMessageBubble(String sender, String text, String imagePath) {
        boolean isUser = sender.equals("You");

        VBox bubbleContainer = new VBox(8);
        bubbleContainer.setAlignment(Pos.CENTER_LEFT);
        bubbleContainer.setFillWidth(true);
        bubbleContainer.prefWidthProperty().bind(chatBox.widthProperty());
        bubbleContainer.maxWidthProperty().bind(chatBox.widthProperty());

        if (isUser) {
            // If user sent a screenshot/snip, render the glowing cyan "Captured Snippet" card
            if (imagePath != null && !imagePath.isEmpty()) {
                try {
                    VBox snippetCard = new VBox(8);
                    snippetCard.setAlignment(Pos.CENTER);
                    snippetCard.setFillWidth(true);
                    snippetCard.prefWidthProperty().bind(chatBox.widthProperty());
                    snippetCard.maxWidthProperty().bind(chatBox.widthProperty());
                    snippetCard.setStyle("-fx-background-color: #141b29; -fx-background-radius: 14px; -fx-padding: 10px 12px; -fx-border-color: #22d3ee; -fx-border-width: 1.5px; -fx-border-radius: 14px; -fx-effect: dropshadow(three-pass-box, rgba(34,211,238,0.35), 14, 0, 0, 2);");

                    ImageView iv = new ImageView(new Image(imagePath));
                    iv.setFitWidth(280);
                    iv.setFitHeight(150);
                    iv.setPreserveRatio(true);
                    iv.setStyle("-fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.45), 8, 0, 0, 2);");

                    Label capLabel = new Label("Captured Snippet");
                    capLabel.setStyle("-fx-text-fill: #f1f5f9; -fx-font-size: 13.5px; -fx-font-weight: bold;");

                    snippetCard.getChildren().addAll(iv, capLabel);
                    bubbleContainer.getChildren().add(snippetCard);
                } catch (Exception ignored) {}
            }

            if (text != null && !text.trim().isEmpty() && !"[Uploaded Screenshot]".equals(text.trim()) && !"[Captured Snippet]".equals(text.trim())) {
                VBox userBox = new VBox(6);
                userBox.setFillWidth(true);
                userBox.prefWidthProperty().bind(chatBox.widthProperty());
                userBox.maxWidthProperty().bind(chatBox.widthProperty());
                userBox.setStyle("-fx-background-color: #1e2638; -fx-background-radius: 14px; -fx-padding: 10px 14px; -fx-border-color: #2e3a52; -fx-border-radius: 14px;");

                Label senderLabel = new Label("👤 You");
                senderLabel.setStyle("-fx-text-fill: #38bdf8; -fx-font-size: 11px; -fx-font-weight: bold;");

                VBox renderedContent = MarkdownRenderer.render(text, true, null);
                renderedContent.setFillWidth(true);
                renderedContent.prefWidthProperty().bind(userBox.widthProperty().subtract(28));
                renderedContent.maxWidthProperty().bind(userBox.widthProperty().subtract(28));

                userBox.getChildren().addAll(senderLabel, renderedContent);
                bubbleContainer.getChildren().add(userBox);
            }
        } else {
            // Rich "AI FIX & EXPLANATION  ⌃" Card matching Image 3
            VBox aiCard = new VBox(10);
            aiCard.setFillWidth(true);
            aiCard.prefWidthProperty().bind(chatBox.widthProperty());
            aiCard.maxWidthProperty().bind(chatBox.widthProperty());
            aiCard.setStyle("-fx-background-color: #181f2e; -fx-background-radius: 14px; -fx-padding: 14px 16px; -fx-border-color: #2b364d; -fx-border-width: 1.2px; -fx-border-radius: 14px; -fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.35), 10, 0, 0, 2);");

            HBox headerRow = new HBox(8);
            headerRow.setAlignment(Pos.CENTER_LEFT);
            String headerTitle = "Student".equalsIgnoreCase(currentMode) ? "AI SOLUTION & EXPLANATION" : "AI FIX & EXPLANATION";
            Label titleLabel = new Label(headerTitle);
            titleLabel.setStyle("-fx-text-fill: #e2e8f0; -fx-font-size: 11.5px; -fx-font-weight: bold;");

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);

            Label chevronLabel = new Label("⌃");
            chevronLabel.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 13px; -fx-font-weight: bold; -fx-cursor: hand;");

            VBox renderedContent = MarkdownRenderer.render(text, false, followUpPrompt -> {
                userInput.setText(followUpPrompt);
                sendMessage();
            });
            renderedContent.setFillWidth(true);
            renderedContent.prefWidthProperty().bind(aiCard.widthProperty().subtract(32));
            renderedContent.maxWidthProperty().bind(aiCard.widthProperty().subtract(32));

            headerRow.setOnMouseClicked(e -> {
                boolean vis = renderedContent.isVisible();
                renderedContent.setVisible(!vis);
                renderedContent.setManaged(!vis);
                chevronLabel.setText(vis ? "⌄" : "⌃");
            });

            headerRow.getChildren().addAll(titleLabel, spacer, chevronLabel);
            aiCard.getChildren().addAll(headerRow, renderedContent);
            bubbleContainer.getChildren().add(aiCard);
        }

        chatBox.getChildren().add(bubbleContainer);

        // Scroll to bottom and lock hvalue strictly to 0 after layout pass
        chatScrollPane.setHvalue(0.0);
        chatScrollPane.setVvalue(1.0);
        Platform.runLater(() -> {
            chatBox.applyCss();
            chatBox.layout();
            chatScrollPane.layout();
            chatScrollPane.setHvalue(0.0);
            chatScrollPane.setVvalue(1.0);
        });
    }

    // ==============================================================================
    // USER AUTHENTICATION & CONVERSATION SYNC IMPLEMENTATION
    // ==============================================================================

    @FXML
    public void handleAuthAction() {
        if (loggedInUserId != null) {
            // Confirm Logout Dialog
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            alert.setTitle("SnipTutor - Logout");
            alert.setHeaderText("Sign out from @" + loggedInUsername + "?");
            alert.setContentText("Your conversation history is securely saved in the database. Are you sure you want to sign out?");

            DialogPane dialogPane = alert.getDialogPane();
            dialogPane.setStyle("-fx-background-color: #1e1f20; -fx-font-family: 'Segoe UI', sans-serif;");
            
            Optional<ButtonType> result = alert.showAndWait();
            if (result.isPresent() && result.get() == ButtonType.OK) {
                logout();
            }
        } else {
            showAuthDialog();
        }
    }

    private void showAuthDialog() {
        Stage authStage = new Stage();
        authStage.initModality(Modality.APPLICATION_MODAL);
        if (stage != null) authStage.initOwner(stage);
        authStage.setTitle("SnipTutor - Account Sign In");

        VBox root = new VBox(14);
        root.setAlignment(Pos.CENTER);
        root.setStyle("-fx-background-color: #1e1f20; -fx-padding: 24px; -fx-font-family: 'Segoe UI', sans-serif;");
        root.setPrefWidth(340);

        Label titleLabel = new Label("✨ SnipTutor Account");
        titleLabel.setStyle("-fx-text-fill: #ffffff; -fx-font-size: 16px; -fx-font-weight: bold;");

        Label subLabel = new Label("Sign in to save and access your conversation history across sessions.");
        subLabel.setWrapText(true);
        subLabel.setStyle("-fx-text-fill: #9aa0a6; -fx-font-size: 11px; -fx-text-alignment: center;");

        final boolean[] isRegisterMode = {false};
        HBox toggleBox = new HBox(6);
        toggleBox.setAlignment(Pos.CENTER);
        toggleBox.setStyle("-fx-background-color: #131314; -fx-background-radius: 10px; -fx-padding: 3px;");

        Button tabLogin = new Button("Sign In");
        Button tabRegister = new Button("Create Account");

        tabLogin.setStyle("-fx-background-color: #2b2c2f; -fx-text-fill: #ffffff; -fx-background-radius: 8px; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 5 14; -fx-cursor: hand;");
        tabRegister.setStyle("-fx-background-color: transparent; -fx-text-fill: #9aa0a6; -fx-background-radius: 8px; -fx-font-size: 11px; -fx-padding: 5 14; -fx-cursor: hand;");

        HBox.setHgrow(tabLogin, Priority.ALWAYS);
        HBox.setHgrow(tabRegister, Priority.ALWAYS);
        tabLogin.setMaxWidth(Double.MAX_VALUE);
        tabRegister.setMaxWidth(Double.MAX_VALUE);
        toggleBox.getChildren().addAll(tabLogin, tabRegister);

        VBox formBox = new VBox(10);
        TextField usernameField = new TextField();
        usernameField.setPromptText("Username");
        usernameField.setStyle("-fx-background-color: #2b2c2f; -fx-text-fill: #ffffff; -fx-prompt-text-fill: #8e918f; -fx-background-radius: 8px; -fx-padding: 8 12; -fx-font-size: 12px;");

        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Password");
        passwordField.setStyle("-fx-background-color: #2b2c2f; -fx-text-fill: #ffffff; -fx-prompt-text-fill: #8e918f; -fx-background-radius: 8px; -fx-padding: 8 12; -fx-font-size: 12px;");

        Label statusMsgLabel = new Label("");
        statusMsgLabel.setWrapText(true);
        statusMsgLabel.setStyle("-fx-text-fill: #f28b82; -fx-font-size: 11px;");

        Button btnSubmit = new Button("Sign In");
        btnSubmit.setMaxWidth(Double.MAX_VALUE);
        btnSubmit.setStyle("-fx-background-color: #1a73e8; -fx-text-fill: #ffffff; -fx-background-radius: 8px; -fx-font-size: 12px; -fx-font-weight: bold; -fx-padding: 8 0; -fx-cursor: hand;");

        tabLogin.setOnAction(e -> {
            isRegisterMode[0] = false;
            tabLogin.setStyle("-fx-background-color: #2b2c2f; -fx-text-fill: #ffffff; -fx-background-radius: 8px; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 5 14; -fx-cursor: hand;");
            tabRegister.setStyle("-fx-background-color: transparent; -fx-text-fill: #9aa0a6; -fx-background-radius: 8px; -fx-font-size: 11px; -fx-padding: 5 14; -fx-cursor: hand;");
            btnSubmit.setText("Sign In");
            statusMsgLabel.setText("");
        });

        tabRegister.setOnAction(e -> {
            isRegisterMode[0] = true;
            tabRegister.setStyle("-fx-background-color: #2b2c2f; -fx-text-fill: #ffffff; -fx-background-radius: 8px; -fx-font-size: 11px; -fx-font-weight: bold; -fx-padding: 5 14; -fx-cursor: hand;");
            tabLogin.setStyle("-fx-background-color: transparent; -fx-text-fill: #9aa0a6; -fx-background-radius: 8px; -fx-font-size: 11px; -fx-padding: 5 14; -fx-cursor: hand;");
            btnSubmit.setText("Create Account");
            statusMsgLabel.setText("");
        });

        Runnable submitAction = () -> {
            String u = usernameField.getText().trim();
            String p = passwordField.getText();
            if (u.isEmpty() || p.isEmpty()) {
                statusMsgLabel.setText("Please enter both username and password.");
                return;
            }

            btnSubmit.setDisable(true);
            btnSubmit.setText("Connecting...");
            statusMsgLabel.setText("");

            String endpoint = isRegisterMode[0] ? "/auth/register/" : "/auth/login/";
            String jsonPayload = "{\"username\":" + escapeJson(u) + ",\"password\":" + escapeJson(p) + "}";

            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BACKEND_URL + endpoint))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload, StandardCharsets.UTF_8))
                .build();

            client.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenAccept(res -> {
                    String body = res.body();
                    Platform.runLater(() -> {
                        btnSubmit.setDisable(false);
                        btnSubmit.setText(isRegisterMode[0] ? "Create Account" : "Sign In");
                        try {
                            Object parsed = JsonUtil.parse(body);
                            if (parsed instanceof Map) {
                                @SuppressWarnings("unchecked")
                                Map<String, Object> map = (Map<String, Object>) parsed;
                                String status = (String) map.get("status");
                                if ("ok".equalsIgnoreCase(status)) {
                                    Number uidNum = (Number) map.get("user_id");
                                    int uid = uidNum != null ? uidNum.intValue() : 1;
                                    String uname = (String) map.get("username");
                                    if (uname == null) uname = u;

                                    setAuthenticatedUser(uid, uname);
                                    saveSession(uid, uname);
                                    loadConversationsLocally();
                                    renderConversationsList();
                                    authStage.close();
                                    loadConversationsFromBackend(uid);
                                } else {
                                    String msg = (String) map.get("message");
                                    statusMsgLabel.setText(msg != null ? msg : "Authentication failed.");
                                }
                            } else {
                                statusMsgLabel.setText("Unexpected server response.");
                            }
                        } catch (Exception ex) {
                            statusMsgLabel.setText("Error parsing response: " + ex.getMessage());
                        }
                    });
                })
                .exceptionally(ex -> {
                    Platform.runLater(() -> {
                        btnSubmit.setDisable(false);
                        btnSubmit.setText(isRegisterMode[0] ? "Create Account" : "Sign In");
                        statusMsgLabel.setText("Connection error: " + (ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage()));
                    });
                    return null;
                });
        };

        btnSubmit.setOnAction(e -> submitAction.run());
        usernameField.setOnAction(e -> passwordField.requestFocus());
        passwordField.setOnAction(e -> submitAction.run());

        formBox.getChildren().addAll(usernameField, passwordField, statusMsgLabel, btnSubmit);
        root.getChildren().addAll(titleLabel, subLabel, toggleBox, formBox);

        Scene scene = new Scene(root);
        authStage.setScene(scene);
        authStage.show();
    }

    private void setAuthenticatedUser(int userId, String username) {
        this.loggedInUserId = userId;
        this.loggedInUsername = username;

        if (userNameLabel != null) userNameLabel.setText(username);
        if (userStatusLabel != null) userStatusLabel.setText("Online");
        if (btnAuthAction != null) {
            btnAuthAction.setText("Logout");
            btnAuthAction.setStyle("-fx-background-color: #3c4043; -fx-text-fill: #e3e3e3; -fx-background-radius: 10; -fx-font-size: 10px; -fx-padding: 3 8; -fx-cursor: hand;");
        }
    }

    private void logout() {
        this.loggedInUserId = null;
        this.loggedInUsername = null;
        clearSession();

        if (userNameLabel != null) userNameLabel.setText("Guest");
        if (userStatusLabel != null) userStatusLabel.setText("Not Logged In");
        if (btnAuthAction != null) {
            btnAuthAction.setText("Login");
            btnAuthAction.setStyle("-fx-background-color: #1a73e8; -fx-text-fill: white; -fx-background-radius: 10; -fx-font-size: 10px; -fx-font-weight: bold; -fx-padding: 3 8; -fx-cursor: hand;");
        }

        conversations.clear();
        createNewChat();
    }

    private void saveSession(int userId, String username) {
        try {
            File dir = new File(System.getProperty("user.home"), ".sniptutor");
            if (!dir.exists()) dir.mkdirs();
            File file = new File(dir, "session.properties");
            Properties p = new Properties();
            p.setProperty("user_id", String.valueOf(userId));
            p.setProperty("username", username);
            try (FileOutputStream fos = new FileOutputStream(file)) {
                p.store(fos, "SnipTutor User Session");
            }
        } catch (Exception ignored) {}
    }

    private void loadSession() {
        int uid = -1;
        String uname = null;
        try {
            File file = new File(new File(System.getProperty("user.home"), ".sniptutor"), "session.properties");
            if (file.exists()) {
                Properties p = new Properties();
                try (FileInputStream fis = new FileInputStream(file)) {
                    p.load(fis);
                }
                String uidStr = p.getProperty("user_id");
                String u = p.getProperty("username");
                if (uidStr != null && u != null && !uidStr.trim().isEmpty() && !u.trim().isEmpty()) {
                    uid = Integer.parseInt(uidStr.trim());
                    uname = u.trim();
                }
            }
        } catch (Exception ignored) {}

        if (uid > 0 && uname != null) {
            setAuthenticatedUser(uid, uname);
        }

        // 1. Immediately load local conversations from disk (0ms delay)
        loadConversationsLocally();

        // 2. Start with a clean new chat immediately while keeping all history in the sidebar
        if (conversations.isEmpty() || !conversations.get(0).getMessages().isEmpty()) {
            Conversation freshChat = new Conversation("New Chat");
            conversations.add(0, freshChat);
            selectConversation(freshChat);
        } else {
            selectConversation(conversations.get(0));
        }

        // 3. Asynchronously sync any cloud conversations in the background
        if (uid > 0) {
            loadConversationsFromBackend(uid);
        }
    }

    private void clearSession() {
        try {
            File file = new File(new File(System.getProperty("user.home"), ".sniptutor"), "session.properties");
            if (file.exists()) {
                file.delete();
            }
        } catch (Exception ignored) {}
    }

    private void loadConversationsFromBackend(int userId) {
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create(BACKEND_URL + "/conversations/?user_id=" + userId))
            .timeout(java.time.Duration.ofSeconds(20))
            .GET()
            .build();

        client.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
            .thenAccept(res -> {
                String body = res.body();
                Platform.runLater(() -> {
                    try {
                        Object parsed = JsonUtil.parse(body);
                        if (parsed instanceof Map) {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> map = (Map<String, Object>) parsed;
                            String status = (String) map.get("status");
                            if ("ok".equalsIgnoreCase(status)) {
                                @SuppressWarnings("unchecked")
                                List<Object> list = (List<Object>) map.get("conversations");
                                if (list != null && !list.isEmpty()) {
                                    boolean changed = false;
                                    Set<String> existingIds = new HashSet<>();
                                    for (Conversation c : conversations) {
                                        existingIds.add(c.getId());
                                    }

                                    for (Object obj : list) {
                                        if (obj instanceof Map) {
                                            @SuppressWarnings("unchecked")
                                            Map<String, Object> cMap = (Map<String, Object>) obj;
                                            String cid = (String) cMap.get("id");
                                            if (cid == null || existingIds.contains(cid)) continue;

                                            String title = (String) cMap.get("title");
                                            Conversation conv = new Conversation(cid, title != null ? title : "Chat");

                                            @SuppressWarnings("unchecked")
                                            List<Object> msgList = (List<Object>) cMap.get("messages");
                                            if (msgList != null) {
                                                for (Object mObj : msgList) {
                                                    if (mObj instanceof Map) {
                                                        @SuppressWarnings("unchecked")
                                                        Map<String, Object> mMap = (Map<String, Object>) mObj;
                                                        String sender = (String) mMap.get("sender");
                                                        String text = (String) mMap.get("text");
                                                        String imgPath = (String) mMap.get("image_path");
                                                        conv.addMessage(sender, text, imgPath);
                                                    }
                                                }
                                            }
                                            conversations.add(conv);
                                            existingIds.add(cid);
                                            changed = true;
                                        }
                                    }

                                    if (changed) {
                                        saveConversationsLocally();
                                        renderConversationsList();
                                    }
                                }
                            }
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                });
            })
            .exceptionally(ex -> null);
    }

    private void syncConversationToBackend(Conversation conv) {
        if (loggedInUserId == null || conv == null) return;
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("{");
            sb.append("\"user_id\":").append(loggedInUserId).append(",");
            sb.append("\"conversation_id\":").append(escapeJson(conv.getId())).append(",");
            sb.append("\"title\":").append(escapeJson(conv.getTitle())).append(",");
            sb.append("\"messages\":[");
            List<ChatMessage> msgs = conv.getMessages();
            for (int i = 0; i < msgs.size(); i++) {
                ChatMessage m = msgs.get(i);
                sb.append("{");
                sb.append("\"sender\":").append(escapeJson(m.getSender())).append(",");
                sb.append("\"text\":").append(escapeJson(m.getText())).append(",");
                sb.append("\"image_path\":").append(m.getImagePath() != null ? escapeJson(m.getImagePath()) : "null");
                sb.append("}");
                if (i < msgs.size() - 1) sb.append(",");
            }
            sb.append("]}");

            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BACKEND_URL + "/conversations/save/"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(sb.toString(), StandardCharsets.UTF_8))
                .build();

            client.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void deleteConversationFromBackend(String conversationId) {
        if (loggedInUserId == null || conversationId == null) return;
        try {
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BACKEND_URL + "/conversations/" + conversationId))
                .DELETE()
                .build();
            client.sendAsync(req, HttpResponse.BodyHandlers.discarding());
        } catch (Exception ignored) {}
    }

    // ==============================================================================
    // WINDOW DOCKING & SCREEN ACTIONS
    // ==============================================================================

    public void applyInitialDock() {
        if (stage == null) return;

        javafx.geometry.Rectangle2D visualBounds = javafx.stage.Screen.getPrimary().getVisualBounds();
        double screenWidth = visualBounds.getWidth();
        double screenHeight = visualBounds.getHeight();
        double dockWidth = Math.max(370, screenWidth * 0.28);
        int workspaceWidth = (int) (visualBounds.getMaxX() - dockWidth);
        int workspaceHeight = (int) screenHeight;

        standardX = Math.max(0, (screenWidth - 950) / 2);
        standardY = Math.max(0, (screenHeight - 650) / 2);
        standardWidth = 950;
        standardHeight = 650;

        stage.setX(visualBounds.getMaxX() - dockWidth);
        stage.setY(visualBounds.getMinY());
        stage.setWidth(dockWidth);
        stage.setHeight(screenHeight);
        stage.setAlwaysOnTop(false);
        isSideDocked = true;

        if (btnSideDock != null) {
            btnSideDock.setText("🗗");
            btnSideDock.setStyle("-fx-background-color: #1e2636; -fx-text-fill: #38bdf8; -fx-background-radius: 10px; -fx-border-color: #2e3a52; -fx-border-radius: 10px; -fx-cursor: hand; -fx-font-weight: bold; -fx-font-size: 12px; -fx-padding: 4 9;");
        }

        // 1. Actively snap all background windows to left 72%
        autoSnapBackgroundAppToLeft(workspaceWidth, workspaceHeight);

        // 2. Tell OS to resize desktop work area so ALL apps reflow within left 72%
        try {
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BACKEND_URL + "/set-os-workarea/?dock_width=" + ((int) dockWidth)))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
            client.sendAsync(req, HttpResponse.BodyHandlers.discarding());
        } catch (Exception ignored) {}
    }

    @FXML
    public void snapAllTabs() {
        if (stage == null) return;
        javafx.geometry.Rectangle2D visualBounds = javafx.stage.Screen.getPrimary().getVisualBounds();
        double screenWidth = visualBounds.getWidth();
        double screenHeight = visualBounds.getHeight();
        double dockWidth = Math.max(370, screenWidth * 0.28);
        int workspaceWidth = (int) (visualBounds.getMaxX() - dockWidth);
        int workspaceHeight = (int) screenHeight;

        autoSnapBackgroundAppToLeft(workspaceWidth, workspaceHeight);

        try {
            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(BACKEND_URL + "/set-os-workarea/?dock_width=" + ((int) dockWidth)))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
            client.sendAsync(req, HttpResponse.BodyHandlers.discarding());
        } catch (Exception ignored) {}
    }

    @FXML
    public void toggleSideDocking() {
        if (stage == null) return;
        if (!isSideDocked) {
            applyInitialDock();
        } else {
            // Restore to standard center window
            stage.setX(standardX > 0 ? standardX : 100);
            stage.setY(standardY > 0 ? standardY : 100);
            stage.setWidth(standardWidth > 0 ? standardWidth : 950);
            stage.setHeight(standardHeight > 0 ? standardHeight : 650);
            stage.setAlwaysOnTop(false);
            isSideDocked = false;

            // Restore Windows OS Work Area locally & via backend
            restoreLocalOsWorkArea();
            try {
                HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(BACKEND_URL + "/restore-os-workarea/"))
                    .POST(HttpRequest.BodyPublishers.noBody())
                    .build();
                client.sendAsync(req, HttpResponse.BodyHandlers.discarding());
            } catch (Exception ignored) {}

            if (btnSideDock != null) {
                btnSideDock.setText("🗔");
                btnSideDock.setStyle("-fx-background-color: #1e2636; -fx-text-fill: #c084fc; -fx-background-radius: 10px; -fx-border-color: #2e3a52; -fx-border-radius: 10px; -fx-cursor: hand; -fx-font-weight: bold; -fx-font-size: 12px; -fx-padding: 4 9;");
            }
        }
    }

    public static void restoreLocalOsWorkArea() {
        new Thread(() -> {
            try {
                String psScript = "$code = @'\n"
                    + "using System;\n"
                    + "using System.Runtime.InteropServices;\n"
                    + "public class WorkAreaRestorer {\n"
                    + "    [StructLayout(LayoutKind.Sequential)] public struct RECT { public int Left, Top, Right, Bottom; }\n"
                    + "    [DllImport(\"user32.dll\")] public static extern int GetSystemMetrics(int nIndex);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern bool SystemParametersInfo(uint uiAction, uint uiParam, ref RECT pvParam, uint fWinIni);\n"
                    + "    public static void Restore() {\n"
                    + "        RECT curr = new RECT();\n"
                    + "        SystemParametersInfo(0x0030, 0, ref curr, 0);\n"
                    + "        int screenW = GetSystemMetrics(0);\n"
                    + "        curr.Left = 0;\n"
                    + "        curr.Right = screenW;\n"
                    + "        SystemParametersInfo(0x002F, 0, ref curr, 0x0003);\n"
                    + "    }\n"
                    + "}\n"
                    + "'@\n"
                    + "Add-Type -TypeDefinition $code -ErrorAction SilentlyContinue\n"
                    + "[WorkAreaRestorer]::Restore()\n";
                byte[] encodedBytes = psScript.getBytes(StandardCharsets.UTF_16LE);
                String base64Cmd = Base64.getEncoder().encodeToString(encodedBytes);
                new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", base64Cmd).start();
            } catch (Exception ignored) {}
        }).start();
    }

    private void autoSnapBackgroundAppToLeft(int targetWidth, int targetHeight) {
        new Thread(() -> {
            try {
                long myPid = ProcessHandle.current().pid();
                String psScript = "$code = @'\n"
                    + "using System;\n"
                    + "using System.Runtime.InteropServices;\n"
                    + "using System.Text;\n"
                    + "using System.Collections.Generic;\n"
                    + "public class WindowSnapper {\n"
                    + "    [DllImport(\"user32.dll\")] public static extern bool SystemParametersInfo(uint uiAction, uint uiParam, ref RECT pvParam, uint fWinIni);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern bool ShowWindow(IntPtr hWnd, int nCmdShow);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern bool SetWindowPos(IntPtr hWnd, IntPtr hWndInsertAfter, int X, int Y, int cx, int cy, uint uFlags);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern bool MoveWindow(IntPtr hWnd, int X, int Y, int nWidth, int nHeight, bool bRepaint);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern IntPtr SendMessage(IntPtr hWnd, uint Msg, IntPtr wParam, IntPtr lParam);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern bool IsWindowVisible(IntPtr hWnd);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern bool IsIconic(IntPtr hWnd);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern bool IsZoomed(IntPtr hWnd);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern int GetWindowText(IntPtr hWnd, StringBuilder lpString, int nMaxCount);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern int GetWindowTextLength(IntPtr hWnd);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern int GetClassName(IntPtr hWnd, StringBuilder lpString, int nMaxCount);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern bool EnumWindows(EnumWindowsProc lpEnumFunc, IntPtr lParam);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern IntPtr GetShellWindow();\n"
                    + "    [DllImport(\"user32.dll\")] public static extern int GetWindowLong(IntPtr hWnd, int nIndex);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern bool GetWindowRect(IntPtr hWnd, out RECT lpRect);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern uint GetWindowThreadProcessId(IntPtr hWnd, out uint lpdwProcessId);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern bool GetWindowPlacement(IntPtr hWnd, ref WINDOWPLACEMENT lpwndpl);\n"
                    + "    [DllImport(\"user32.dll\")] public static extern bool SetWindowPlacement(IntPtr hWnd, ref WINDOWPLACEMENT lpwndpl);\n"
                    + "    public delegate bool EnumWindowsProc(IntPtr hWnd, IntPtr lParam);\n"
                    + "    [StructLayout(LayoutKind.Sequential)] public struct POINT { public int X; public int Y; }\n"
                    + "    [StructLayout(LayoutKind.Sequential)] public struct RECT { public int Left, Top, Right, Bottom; }\n"
                    + "    [StructLayout(LayoutKind.Sequential)] public struct WINDOWPLACEMENT {\n"
                    + "        public int length;\n"
                    + "        public int flags;\n"
                    + "        public int showCmd;\n"
                    + "        public POINT ptMinPosition;\n"
                    + "        public POINT ptMaxPosition;\n"
                    + "        public RECT rcNormalPosition;\n"
                    + "    }\n"
                    + "    private static bool ShouldSkip(IntPtr hWnd, IntPtr shell, uint myPid, out string title) {\n"
                    + "        title = \"\";\n"
                    + "        try {\n"
                    + "            if (hWnd == shell || !IsWindowVisible(hWnd) || IsIconic(hWnd)) return true;\n"
                    + "            int len = GetWindowTextLength(hWnd);\n"
                    + "            if (len == 0) return true;\n"
                    + "            StringBuilder sb = new StringBuilder(len + 1);\n"
                    + "            GetWindowText(hWnd, sb, len + 1);\n"
                    + "            title = sb.ToString();\n"
                    + "            if (title.StartsWith(\"SnipTutor - Universal AI Side-Workflow\", StringComparison.OrdinalIgnoreCase)) return true;\n"
                    + "            uint winPid = 0;\n"
                    + "            GetWindowThreadProcessId(hWnd, out winPid);\n"
                    + "            if (winPid == myPid && title.Contains(\"SnipTutor - Universal AI\")) return true;\n"
                    + "            StringBuilder sbCls = new StringBuilder(256);\n"
                    + "            GetClassName(hWnd, sbCls, 256);\n"
                    + "            string cls = sbCls.ToString();\n"
                    + "            if (cls == \"Progman\" || cls == \"Shell_TrayWnd\" || cls == \"Shell_SecondaryTrayWnd\") return true;\n"
                    + "            if (title == \"Program Manager\" || title == \"Windows Input Experience\" || title == \"Settings\") return true;\n"
                    + "            int style = GetWindowLong(hWnd, -16);\n"
                    + "            if ((style & 0x40000000) != 0) return true;\n"
                    + "            RECT r;\n"
                    + "            GetWindowRect(hWnd, out r);\n"
                    + "            if ((r.Right - r.Left) < 50 || (r.Bottom - r.Top) < 50) return true;\n"
                    + "            return false;\n"
                    + "        } catch { return true; }\n"
                    + "    }\n"
                    + "    private static void ResizeOneWindow(IntPtr hWnd, int targetW, int targetH) {\n"
                    + "        try {\n"
                    + "            WINDOWPLACEMENT wp = new WINDOWPLACEMENT();\n"
                    + "            wp.length = Marshal.SizeOf(wp);\n"
                    + "            GetWindowPlacement(hWnd, ref wp);\n"
                    + "            if (IsZoomed(hWnd) || wp.showCmd == 3) {\n"
                    + "                wp.showCmd = 4;\n"
                    + "                wp.rcNormalPosition.Left = 0;\n"
                    + "                wp.rcNormalPosition.Top = 0;\n"
                    + "                wp.rcNormalPosition.Right = targetW;\n"
                    + "                wp.rcNormalPosition.Bottom = targetH;\n"
                    + "                SetWindowPlacement(hWnd, ref wp);\n"
                    + "                SendMessage(hWnd, 0x0112, (IntPtr)0xF120, IntPtr.Zero);\n"
                    + "                ShowWindow(hWnd, 4);\n"
                    + "            }\n"
                    + "            MoveWindow(hWnd, 0, 0, targetW, targetH, true);\n"
                    + "            SetWindowPos(hWnd, IntPtr.Zero, 0, 0, targetW, targetH, 0x0054);\n"
                    + "        } catch {}\n"
                    + "    }\n"
                    + "    public static void SnapAll(int targetW, int targetH, uint myPid) {\n"
                    + "        try {\n"
                    + "            RECT wa = new RECT();\n"
                    + "            SystemParametersInfo(0x0030, 0, ref wa, 0);\n"
                    + "            wa.Right = targetW;\n"
                    + "            SystemParametersInfo(0x002F, 0, ref wa, 0x0003);\n"
                    + "        } catch {}\n"
                    + "        IntPtr shell = GetShellWindow();\n"
                    + "        EnumWindows((hWnd, lParam) => {\n"
                    + "            string title;\n"
                    + "            if (!ShouldSkip(hWnd, shell, myPid, out title)) {\n"
                    + "                ResizeOneWindow(hWnd, targetW, targetH);\n"
                    + "            }\n"
                    + "            return true;\n"
                    + "        }, IntPtr.Zero);\n"
                    + "        System.Threading.Thread.Sleep(90);\n"
                    + "        EnumWindows((hWnd, lParam) => {\n"
                    + "            string title;\n"
                    + "            if (!ShouldSkip(hWnd, shell, myPid, out title)) {\n"
                    + "                ResizeOneWindow(hWnd, targetW, targetH);\n"
                    + "            }\n"
                    + "            return true;\n"
                    + "        }, IntPtr.Zero);\n"
                    + "        System.Threading.Thread.Sleep(150);\n"
                    + "        EnumWindows((hWnd, lParam) => {\n"
                    + "            string title;\n"
                    + "            if (!ShouldSkip(hWnd, shell, myPid, out title)) {\n"
                    + "                ResizeOneWindow(hWnd, targetW, targetH);\n"
                    + "            }\n"
                    + "            return true;\n"
                    + "        }, IntPtr.Zero);\n"
                    + "    }\n"
                    + "}\n"
                    + "'@\n"
                    + "Add-Type -TypeDefinition $code -ErrorAction SilentlyContinue\n"
                    + "[WindowSnapper]::SnapAll(" + targetWidth + ", " + targetHeight + ", " + myPid + ")\n";

                byte[] encodedBytes = psScript.getBytes(StandardCharsets.UTF_16LE);
                String base64Cmd = Base64.getEncoder().encodeToString(encodedBytes);

                ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", base64Cmd);
                pb.start();
            } catch (Exception ignored) {}
        }).start();
    }

    @FXML
    public void captureFullActiveScreen() {
        try {
            boolean wasAlwaysOnTop = (stage != null && stage.isAlwaysOnTop());
            if (stage != null) {
                stage.setOpacity(0.0);
            }
            new Thread(() -> {
                try {
                    Thread.sleep(200); // brief moment to let OS render underlying screen
                    java.awt.Robot robot = new java.awt.Robot();
                    javafx.geometry.Rectangle2D screenBounds = javafx.stage.Screen.getPrimary().getBounds();
                    java.awt.Rectangle area = new java.awt.Rectangle(
                        (int) screenBounds.getMinX(),
                        (int) screenBounds.getMinY(),
                        (int) screenBounds.getWidth(),
                        (int) screenBounds.getHeight()
                    );
                    java.awt.image.BufferedImage screenCapture = robot.createScreenCapture(area);

                    String userHome = System.getProperty("user.home");
                    java.io.File snipDir = new java.io.File(userHome, "Pictures/SnipTutor");
                    if (!snipDir.exists()) snipDir.mkdirs();

                    String timestamp = new java.text.SimpleDateFormat("yyyyMMdd_HHmmss").format(new java.util.Date());
                    java.io.File archivedFile = new java.io.File(snipDir, "ScreenContext_" + timestamp + ".png");
                    javax.imageio.ImageIO.write(screenCapture, "png", archivedFile);

                    // Auto-copy to OS clipboard
                    try {
                        java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                            .setContents(new TransferableImage(screenCapture), null);
                    } catch (Exception ignored) {}

                    Platform.runLater(() -> {
                        if (stage != null) {
                            stage.setOpacity(1.0);
                            if (wasAlwaysOnTop) stage.setAlwaysOnTop(true);
                        }
                        attachFile(archivedFile);
                        userInput.requestFocus();
                    });
                } catch (Exception e) {
                    Platform.runLater(() -> {
                        if (stage != null) stage.setOpacity(1.0);
                    });
                    e.printStackTrace();
                }
            }).start();
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    @FXML
    public void activateSnippingTool() {
        SnippingOverlay overlay = new SnippingOverlay(capturedFile -> {
            attachFile(capturedFile);
            if (stage != null) {
                stage.show();
                stage.setIconified(false);
                stage.toFront();
                stage.requestFocus();
            }
            // Keep the Captured Snippet card visible at the top of the panel AND immediately stream the AI Fix & Explanation!
            if (currentConversation == null) {
                createNewChat();
            }
            Path snipPath = capturedFile.toPath();
            attachedFilePath = null; // Clear pending attachment so pressing Enter later won't duplicate
            String historyContext = buildHistoryContext();
            String autoPrompt = (userInput.getText() != null && !userInput.getText().trim().isEmpty())
                ? userInput.getText().trim()
                : ("Developer".equalsIgnoreCase(currentMode)
                    ? "Identify the exception/issue in this snippet and provide the recommended fix."
                    : "Explain and solve what is shown in this captured snippet step by step.");
            userInput.clear();
            currentConversation.addMessage("You", "[Captured Snippet]", snipPath.toUri().toString());
            saveConversationsLocally();
            if (loggedInUserId != null) syncConversationToBackend(currentConversation);
            sendImageDirectOrFallback(snipPath, autoPrompt, historyContext);
            userInput.requestFocus();
        });
        overlay.show();
    }

    private Path getActiveOrLatestSnippetPath() {
        if (attachedFilePath != null && Files.exists(attachedFilePath)) {
            return attachedFilePath;
        }
        java.io.File localScreenshot = new java.io.File("screenshot.png");
        if (localScreenshot.exists()) {
            return localScreenshot.toPath();
        }
        String userHome = System.getProperty("user.home");
        java.io.File snipDir = new java.io.File(userHome, "Pictures/SnipTutor");
        if (snipDir.exists() && snipDir.isDirectory()) {
            java.io.File[] files = snipDir.listFiles((dir, name) -> name.toLowerCase().endsWith(".png"));
            if (files != null && files.length > 0) {
                java.util.Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
                return files[0].toPath();
            }
        }
        return null;
    }

    @FXML
    private void copyAttachedImageToClipboard() {
        Path targetPath = getActiveOrLatestSnippetPath();
        if (targetPath == null) return;
        try {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(targetPath.toFile());
            if (img != null) {
                java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new TransferableImage(img), null);

                if (btnTopCopy != null) {
                    btnTopCopy.setText("✅ Copied!");
                    new Thread(() -> {
                        try { Thread.sleep(1500); } catch (Exception ignored) {}
                        Platform.runLater(() -> btnTopCopy.setText("📋 Copy"));
                    }).start();
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @FXML
    private void saveAttachedImageAs() {
        Path targetPath = getActiveOrLatestSnippetPath();
        if (targetPath == null) return;
        try {
            javafx.stage.FileChooser fileChooser = new javafx.stage.FileChooser();
            fileChooser.setTitle("Save Snippet");
            fileChooser.setInitialFileName(targetPath.getFileName().toString());
            fileChooser.getExtensionFilters().addAll(
                new javafx.stage.FileChooser.ExtensionFilter("PNG Image (*.png)", "*.png"),
                new javafx.stage.FileChooser.ExtensionFilter("JPEG Image (*.jpg)", "*.jpg"),
                new javafx.stage.FileChooser.ExtensionFilter("All Files", "*.*")
            );
            java.io.File dest = fileChooser.showSaveDialog(stage);
            if (dest != null) {
                Files.copy(targetPath, dest.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                if (btnTopSave != null) {
                    btnTopSave.setText("💾 Saved!");
                    new Thread(() -> {
                        try { Thread.sleep(1500); } catch (Exception ignored) {}
                        Platform.runLater(() -> btnTopSave.setText("💾 Save As"));
                    }).start();
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @FXML
    private void openSnipsFolder() {
        try {
            String userHome = System.getProperty("user.home");
            java.io.File snipDir = new java.io.File(userHome, "Pictures/SnipTutor");
            if (!snipDir.exists()) snipDir.mkdirs();
            if (java.awt.Desktop.isDesktopSupported()) {
                java.awt.Desktop.getDesktop().open(snipDir);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @FXML
    private void openAttachedImageInViewer() {
        Path targetPath = getActiveOrLatestSnippetPath();
        if (targetPath == null) return;
        try {
            if (java.awt.Desktop.isDesktopSupported()) {
                java.awt.Desktop.getDesktop().open(targetPath.toFile());
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @FXML
    private void toggleStudentMode() {
        currentMode = "Student";
        btnStudent.setStyle("-fx-background-color: linear-gradient(to right, #06b6d4, #22d3ee); -fx-text-fill: #ffffff; -fx-font-size: 13px; -fx-font-weight: bold; -fx-background-radius: 19px; -fx-padding: 6 16; -fx-cursor: hand; -fx-effect: dropshadow(three-pass-box, rgba(34,211,238,0.45), 10, 0, 0, 0);");
        btnDeveloper.setStyle("-fx-background-color: transparent; -fx-text-fill: #94a3b8; -fx-font-size: 13px; -fx-font-weight: bold; -fx-background-radius: 19px; -fx-padding: 6 16; -fx-cursor: hand;");
    }

    @FXML
    private void toggleDeveloperMode() {
        currentMode = "Developer";
        btnDeveloper.setStyle("-fx-background-color: linear-gradient(to right, #06b6d4, #22d3ee); -fx-text-fill: #ffffff; -fx-font-size: 13px; -fx-font-weight: bold; -fx-background-radius: 19px; -fx-padding: 6 16; -fx-cursor: hand; -fx-effect: dropshadow(three-pass-box, rgba(34,211,238,0.45), 10, 0, 0, 0);");
        btnStudent.setStyle("-fx-background-color: transparent; -fx-text-fill: #94a3b8; -fx-font-size: 13px; -fx-font-weight: bold; -fx-background-radius: 19px; -fx-padding: 6 16; -fx-cursor: hand;");
    }

    private String escapeJson(String raw) {
        if (raw == null) return "\"\"";
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < ' ') {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append("\"");
        return sb.toString();
    }

    private String extractJsonField(String json, String key) {
        if (json == null) return null;
        String pattern = "\"" + key + "\":";
        int start = json.indexOf(pattern);
        if (start == -1) return null;
        start += pattern.length();
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) {
            start++;
        }
        if (start >= json.length()) return null;

        if (json.charAt(start) == '"') {
            start++;
            StringBuilder val = new StringBuilder();
            boolean escaped = false;
            for (int i = start; i < json.length(); i++) {
                char c = json.charAt(i);
                if (escaped) {
                    if (c == 'n') val.append('\n');
                    else if (c == 'r') val.append('\r');
                    else if (c == 't') val.append('\t');
                    else if (c == '"') val.append('"');
                    else if (c == '\\') val.append('\\');
                    else val.append(c);
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    return val.toString();
                } else {
                    val.append(c);
                }
            }
        }
        return null;
    }
}
