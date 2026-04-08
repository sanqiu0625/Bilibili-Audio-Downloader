package com.bilidown.ui.controller;

import com.bilidown.core.model.AudioFormat;
import com.bilidown.core.model.AudioQuality;
import com.bilidown.core.model.VideoInfo;
import com.bilidown.downloader.DownloadManager;
import com.bilidown.parser.PlaylistParser;
import com.bilidown.parser.PlaylistParser.SpacePageResult;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Component
@Scope("prototype")
public class VideoSelectionController implements Initializable {

    private static final Logger log = LoggerFactory.getLogger(VideoSelectionController.class);
    private static final int PAGE_SIZE = 30;

    @FXML private Label upNameLabel;
    @FXML private Label totalLabel;
    @FXML private Label selectedCountLabel;
    @FXML private Label pageLabel;
    @FXML private Label tablePlaceholder;
    @FXML private TableView<VideoItem> videoTable;
    @FXML private TableColumn<VideoItem, Boolean> checkCol;
    @FXML private TableColumn<VideoItem, Number> indexCol;
    @FXML private TableColumn<VideoItem, String> titleCol;
    @FXML private TableColumn<VideoItem, String> durationCol;
    @FXML private Button prevPageBtn;
    @FXML private Button nextPageBtn;
    @FXML private ComboBox<AudioQuality> qualityCombo;
    @FXML private ComboBox<AudioFormat> formatCombo;

    @Autowired private PlaylistParser playlistParser;
    @Autowired private DownloadManager downloadManager;

    private String mid;
    private int currentPage = 1;
    private int totalPages = 1;
    private int totalCount = 0;
    private final ObservableList<VideoItem> items = FXCollections.observableArrayList();
    private final Map<String, VideoInfo> selectedInfoMap = new LinkedHashMap<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "video-selection-loader");
        t.setDaemon(true);
        return t;
    });

    public static class VideoItem {
        private final BooleanProperty selected = new SimpleBooleanProperty(false);
        private final VideoInfo videoInfo;
        private final int index;

        public VideoItem(VideoInfo info, int index) {
            this.videoInfo = info;
            this.index = index;
        }
        public BooleanProperty selectedProperty() { return selected; }
        public boolean isSelected() { return selected.get(); }
        public void setSelected(boolean v) { selected.set(v); }
        public VideoInfo getVideoInfo() { return videoInfo; }
        public int getIndex() { return index; }
        public String getDurationText() {
            int d = videoInfo.getDuration();
            if (d <= 0) return "--";
            return String.format("%d:%02d", d / 60, d % 60);
        }
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        qualityCombo.getItems().addAll(AudioQuality.values());
        qualityCombo.setValue(AudioQuality.HIGH);
        formatCombo.getItems().addAll(AudioFormat.values());
        formatCombo.setValue(AudioFormat.MP3);

        setupTable();
        videoTable.setItems(items);
        videoTable.setEditable(true);
    }

    private void setupTable() {
        checkCol.setCellValueFactory(d -> d.getValue().selectedProperty());
        checkCol.setCellFactory(CheckBoxTableCell.forTableColumn(checkCol));
        checkCol.setEditable(true);

        indexCol.setCellValueFactory(d -> new javafx.beans.binding.IntegerBinding() {
            { super.bind(); }
            @Override protected int computeValue() { return d.getValue().getIndex(); }
        });
        indexCol.setCellFactory(col -> new TableCell<VideoItem, Number>() {
            @Override protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getIndex() < 0 || getIndex() >= items.size()) { setText(null); return; }
                setText(String.valueOf(items.get(getIndex()).getIndex()));
            }
        });

        titleCol.setCellValueFactory(d -> new javafx.beans.property.SimpleStringProperty(d.getValue().getVideoInfo().getTitle()));
        titleCol.setCellFactory(col -> new TableCell<VideoItem, String>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setTooltip(null); return; }
                setText(item);
                setTooltip(new Tooltip(item));
            }
        });

        durationCol.setCellValueFactory(d -> new javafx.beans.property.SimpleStringProperty(d.getValue().getDurationText()));

        // 监听选中变化以更新计数
        items.addListener((javafx.collections.ListChangeListener<VideoItem>) c -> {
            items.forEach(item -> item.selectedProperty().addListener((obs, o, n) -> updateSelectedCount()));
        });
    }

    public void init(String mid, AudioQuality quality, AudioFormat format) {
        this.mid = mid;
        if (quality != null) qualityCombo.setValue(quality);
        if (format != null) formatCombo.setValue(format);
        loadPage(1);
    }

    private void loadPage(int page) {
        tablePlaceholder.setText("加载中...");
        items.clear();
        prevPageBtn.setDisable(true);
        nextPageBtn.setDisable(true);

        executor.submit(() -> {
            try {
                SpacePageResult result = playlistParser.parseSpacePage(mid, page, PAGE_SIZE);
                List<VideoItem> newItems = new ArrayList<>();
                int startIndex = (page - 1) * PAGE_SIZE + 1;
                for (int i = 0; i < result.videos.size(); i++) {
                    VideoInfo info = result.videos.get(i);
                    VideoItem vi = new VideoItem(info, startIndex + i);
                    vi.setSelected(selectedInfoMap.containsKey(info.getBvid()));
                    vi.selectedProperty().addListener((obs, o, n) -> {
                        String bvid = vi.getVideoInfo().getBvid();
                        if (n) selectedInfoMap.put(bvid, vi.getVideoInfo());
                        else   selectedInfoMap.remove(bvid);
                        updateSelectedCount();
                    });
                    newItems.add(vi);
                }
                totalCount = result.total;
                totalPages = result.totalPages();
                currentPage = page;

                Platform.runLater(() -> {
                    items.setAll(newItems);
                    upNameLabel.setText("UP主：" + (result.videos.isEmpty() ? "--"
                            : result.videos.get(0).getAuthor()));
                    totalLabel.setText("共 " + totalCount + " 个视频");
                    pageLabel.setText("第 " + currentPage + " / " + totalPages + " 页");
                    prevPageBtn.setDisable(currentPage <= 1);
                    nextPageBtn.setDisable(currentPage >= totalPages);
                    tablePlaceholder.setText("暂无视频");
                    updateSelectedCount();
                });
            } catch (Exception e) {
                log.error("加载视频列表失败", e);
                Platform.runLater(() -> {
                    tablePlaceholder.setText("加载失败：" + e.getMessage());
                    prevPageBtn.setDisable(currentPage <= 1);
                    nextPageBtn.setDisable(currentPage >= totalPages);
                });
            }
        });
    }

    private void updateSelectedCount() {
        int count = selectedInfoMap.size();
        Platform.runLater(() -> selectedCountLabel.setText("已选 " + count + " 项"));
    }

    @FXML public void onSelectAll() {
        items.forEach(i -> {
            selectedInfoMap.put(i.getVideoInfo().getBvid(), i.getVideoInfo());
            i.setSelected(true);
        });
        updateSelectedCount();
    }

    @FXML public void onDeselectAll() {
        items.forEach(i -> {
            selectedInfoMap.remove(i.getVideoInfo().getBvid());
            i.setSelected(false);
        });
        updateSelectedCount();
    }

    @FXML public void onPrevPage() {
        if (currentPage > 1) loadPage(currentPage - 1);
    }

    @FXML public void onNextPage() {
        if (currentPage < totalPages) loadPage(currentPage + 1);
    }

    @FXML public void onAddToQueue() {
        AudioQuality quality = qualityCombo.getValue();
        AudioFormat format = formatCombo.getValue();
        List<VideoInfo> selected = new ArrayList<>(selectedInfoMap.values());
        if (selected.isEmpty()) {
            new Alert(Alert.AlertType.INFORMATION, "请先勾选要下载的视频", ButtonType.OK).showAndWait();
            return;
        }
        selected.forEach(info -> downloadManager.submitVideoInfo(info, quality, format));
        Alert alert = new Alert(Alert.AlertType.INFORMATION,
                "已将 " + selected.size() + " 个视频加入下载队列", ButtonType.OK);
        alert.setTitle("加入成功");
        alert.setHeaderText(null);
        alert.showAndWait();
        closeStage();
    }

    @FXML public void onCancel() {
        closeStage();
    }

    private void closeStage() {
        Stage stage = (Stage) videoTable.getScene().getWindow();
        stage.close();
    }
}
