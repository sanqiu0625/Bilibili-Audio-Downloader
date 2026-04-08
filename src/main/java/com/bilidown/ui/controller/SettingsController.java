package com.bilidown.ui.controller;

import com.bilidown.core.config.AppConfig;
import com.bilidown.core.model.AudioFormat;
import com.bilidown.core.model.AudioQuality;
import com.bilidown.downloader.DownloadManager;
import com.bilidown.ffmpeg.FFmpegService;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.File;
import java.net.URL;
import java.util.ResourceBundle;

@Component
public class SettingsController implements Initializable {

    @FXML private TextField downloadPathField;
    @FXML private ComboBox<AudioQuality> defaultQualityCombo;
    @FXML private ComboBox<AudioFormat> defaultFormatCombo;
    @FXML private Spinner<Integer> threadSpinner;
    @FXML private Spinner<Integer> retrySpinner;
    @FXML private TextField ffmpegPathField;
    @FXML private Label ffmpegStatusLabel;
    @FXML private TextArea cookieArea;

    @Autowired private AppConfig appConfig;
    @Autowired private FFmpegService ffmpegService;
    @Autowired private DownloadManager downloadManager;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        defaultQualityCombo.getItems().addAll(AudioQuality.values());
        defaultFormatCombo.getItems().addAll(AudioFormat.values());

        threadSpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 8, 3));
        retrySpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 10, 3));

        loadSettings();
    }

    private void loadSettings() {
        downloadPathField.setText(appConfig.getDownloadPath());
        defaultQualityCombo.setValue(appConfig.getAudioQuality());
        defaultFormatCombo.setValue(appConfig.getAudioFormat());
        threadSpinner.getValueFactory().setValue(appConfig.getDownloadThreads());
        retrySpinner.getValueFactory().setValue(appConfig.getMaxRetry());
        ffmpegPathField.setText(appConfig.getFfmpegPath());
        cookieArea.setText(appConfig.getCookie() != null ? appConfig.getCookie() : "");
    }

    @FXML
    public void onBrowsePath() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("选择下载目录");
        String current = downloadPathField.getText();
        if (current != null && !current.isEmpty()) {
            File dir = new File(current);
            if (dir.exists()) chooser.setInitialDirectory(dir);
        }
        Window window = downloadPathField.getScene().getWindow();
        File selected = chooser.showDialog(window);
        if (selected != null) {
            downloadPathField.setText(selected.getAbsolutePath());
        }
    }

    @FXML
    public void onCheckFfmpeg() {
        String path = ffmpegPathField.getText().trim();
        if (path.isEmpty()) path = "ffmpeg";
        appConfig.setFfmpegPath(path);
        boolean available = ffmpegService.isAvailable();
        if (available) {
            ffmpegStatusLabel.setText("✓ FFmpeg 可用");
            ffmpegStatusLabel.setStyle("-fx-text-fill: #52c41a;");
        } else {
            ffmpegStatusLabel.setText("✗ FFmpeg 未找到，请安装后重试（brew install ffmpeg）");
            ffmpegStatusLabel.setStyle("-fx-text-fill: #ff4d4f;");
        }
    }

    @FXML
    public void onSave() {
        String path = downloadPathField.getText().trim();
        if (!path.isEmpty()) {
            appConfig.setDownloadPath(path);
            new File(path).mkdirs();
        }
        if (defaultQualityCombo.getValue() != null) appConfig.setAudioQuality(defaultQualityCombo.getValue());
        if (defaultFormatCombo.getValue() != null) appConfig.setAudioFormat(defaultFormatCombo.getValue());
        appConfig.setDownloadThreads(threadSpinner.getValue());
        appConfig.setMaxRetry(retrySpinner.getValue());
        String ffmpegPath = ffmpegPathField.getText().trim();
        if (!ffmpegPath.isEmpty()) appConfig.setFfmpegPath(ffmpegPath);
        appConfig.setCookie(cookieArea.getText().trim());
        downloadManager.updateThreadCount(threadSpinner.getValue());
        appConfig.saveAll();
        showAlert(Alert.AlertType.INFORMATION, "保存成功", "设置已保存！");
    }

    @FXML
    public void onReset() {
        downloadPathField.setText(System.getProperty("user.home") + "/BiliDownloads");
        defaultQualityCombo.setValue(AudioQuality.HIGH);
        defaultFormatCombo.setValue(AudioFormat.MP3);
        threadSpinner.getValueFactory().setValue(3);
        retrySpinner.getValueFactory().setValue(3);
        ffmpegPathField.setText("ffmpeg");
        cookieArea.clear();
    }

    private void showAlert(Alert.AlertType type, String title, String content) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }
}
