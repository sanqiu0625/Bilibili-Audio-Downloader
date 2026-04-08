package com.bilidown.ui.controller;

import com.bilidown.core.config.AppConfig;
import com.bilidown.core.model.AudioFormat;
import com.bilidown.core.model.AudioQuality;
import com.bilidown.core.model.VideoInfo;
import com.bilidown.downloader.DownloadManager;
import com.bilidown.parser.PlaylistParser;
import com.bilidown.parser.VideoParser;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.ResourceBundle;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Component
public class MainController implements Initializable {

    private static final Logger log = LoggerFactory.getLogger(MainController.class);

    @FXML private TextField urlField;
    @FXML private Button parseBtn;
    @FXML private Label parseResultLabel;
    @FXML private ComboBox<AudioQuality> qualityCombo;
    @FXML private ComboBox<AudioFormat> formatCombo;
    @FXML private VBox previewBox;
    @FXML private VBox videoInfoBox;
    @FXML private Label statusLabel;
    @FXML private TabPane mainTabPane;

    @Autowired private VideoParser videoParser;
    @Autowired private PlaylistParser playlistParser;
    @Autowired private DownloadManager downloadManager;
    @Autowired private AppConfig appConfig;
    @Autowired private ApplicationContext applicationContext;

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "parse-thread");
        t.setDaemon(true);
        return t;
    });

    private List<VideoInfo.PageInfo> parsedPages;
    private VideoInfo parsedInfo;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        qualityCombo.getItems().addAll(AudioQuality.values());
        qualityCombo.setValue(appConfig.getAudioQuality());

        formatCombo.getItems().addAll(AudioFormat.values());
        formatCombo.setValue(appConfig.getAudioFormat());

        urlField.setOnAction(e -> onParse());
    }

    @FXML
    public void onParse() {
        String url = urlField.getText().trim();
        if (url.isEmpty()) {
            showParseResult("请输入视频链接", true);
            return;
        }
        parseBtn.setDisable(true);
        parseResultLabel.getStyleClass().remove("parse-result-error");
        parseResultLabel.getStyleClass().add("parse-result");
        showParseResult("解析中...", false);
        previewBox.setVisible(false);
        previewBox.setManaged(false);
        parsedInfo = null;
        parsedPages = null;

        executor.submit(() -> {
            try {
                PlaylistParser.PlaylistType type = playlistParser.detectType(url);
                if (type == PlaylistParser.PlaylistType.SPACE
                        || type == PlaylistParser.PlaylistType.SERIES
                        || type == PlaylistParser.PlaylistType.SEASON) {
                    String mid = playlistParser.extractMid(url);
                    if (mid == null) {
                        Platform.runLater(() -> {
                            showParseResult("无法解析UP主ID，请确认链接格式", true);
                            parseBtn.setDisable(false);
                        });
                        return;
                    }
                    Platform.runLater(() -> {
                        showParseResult("正在加载视频列表...", false);
                        parseBtn.setDisable(false);
                        openVideoSelectionDialog(mid);
                    });
                    return;
                }
                String bvid = videoParser.extractBvid(url);
                if (bvid == null) {
                    Platform.runLater(() -> {
                        showParseResult("无法识别BV号，请检查链接格式", true);
                        parseBtn.setDisable(false);
                    });
                    return;
                }
                VideoInfo info = videoParser.parseVideoInfo(bvid);
                parsedInfo = info;
                parsedPages = info.getPages();
                Platform.runLater(() -> {
                    renderPreview(info);
                    parseBtn.setDisable(false);
                });
            } catch (Exception e) {
                log.error("Parse error: {}", e.getMessage(), e);
                Platform.runLater(() -> {
                    showParseResult("解析失败：" + e.getMessage(), true);
                    parseBtn.setDisable(false);
                });
            }
        });
    }

    private void renderPreview(VideoInfo info) {
        videoInfoBox.getChildren().clear();
        addInfoRow("标题", info.getTitle());
        addInfoRow("UP主", info.getAuthor());
        addInfoRow("BV号", info.getBvid());
        int duration = info.getDuration();
        addInfoRow("时长", String.format("%d:%02d", duration / 60, duration % 60));
        if (info.getPages() != null && info.getPages().size() > 1) {
            addInfoRow("分P数", info.getPages().size() + " P");
        }
        previewBox.setVisible(true);
        previewBox.setManaged(true);
        showParseResult("解析成功！", false);
    }

    private void addInfoRow(String key, String value) {
        HBox row = new HBox(12);
        row.getStyleClass().add("video-info-row");
        Label keyLabel = new Label(key + "：");
        keyLabel.getStyleClass().add("video-info-key");
        keyLabel.setMinWidth(60);
        Label valueLabel = new Label(value != null ? value : "--");
        valueLabel.getStyleClass().add("video-info-value");
        valueLabel.setWrapText(true);
        row.getChildren().addAll(keyLabel, valueLabel);
        videoInfoBox.getChildren().add(row);
    }

    @FXML
    public void onAddToQueue() {
        if (parsedInfo == null) return;
        AudioQuality quality = qualityCombo.getValue();
        AudioFormat format = formatCombo.getValue();
        String url = urlField.getText().trim();
        downloadManager.submitUrl(url, quality, format);
        showParseResult("已加入下载队列！", false);
        // 切换到任务管理 Tab
        if (mainTabPane != null) mainTabPane.getSelectionModel().select(1);
        onClearPreview();
    }

    @FXML
    public void onClearPreview() {
        previewBox.setVisible(false);
        previewBox.setManaged(false);
        parseResultLabel.setText("");
        urlField.clear();
        parsedInfo = null;
        parsedPages = null;
    }

    private void showParseResult(String msg, boolean isError) {
        parseResultLabel.setText(msg);
        if (isError) {
            parseResultLabel.getStyleClass().remove("parse-result");
            if (!parseResultLabel.getStyleClass().contains("parse-result-error"))
                parseResultLabel.getStyleClass().add("parse-result-error");
        } else {
            parseResultLabel.getStyleClass().remove("parse-result-error");
            if (!parseResultLabel.getStyleClass().contains("parse-result"))
                parseResultLabel.getStyleClass().add("parse-result");
        }
    }

    public void updateStatus(String text) {
        if (statusLabel != null) statusLabel.setText(text);
    }

    private void openVideoSelectionDialog(String mid) {
        try {
            URL fxmlUrl = getClass().getResource("/fxml/video_selection.fxml");
            FXMLLoader loader = new FXMLLoader(fxmlUrl);
            loader.setCharset(StandardCharsets.UTF_8);
            loader.setControllerFactory(applicationContext::getBean);
            Parent root = loader.load();
            VideoSelectionController controller = loader.getController();
            controller.init(mid, qualityCombo.getValue(), formatCombo.getValue());

            Stage stage = new Stage();
            stage.setTitle("选择要下载的视频 - UP主空间");
            stage.setScene(new Scene(root, 820, 580));
            stage.initOwner(mainTabPane.getScene().getWindow());
            stage.initModality(Modality.WINDOW_MODAL);
            stage.setOnHidden(e -> {
                showParseResult("", false);
                // 自动跳转到任务管理 Tab
                if (mainTabPane != null) mainTabPane.getSelectionModel().select(1);
            });
            stage.show();
            urlField.clear();
        } catch (Exception e) {
            log.error("Failed to open selection dialog", e);
            showParseResult("打开选择窗口失败：" + e.getMessage(), true);
        }
    }
}
