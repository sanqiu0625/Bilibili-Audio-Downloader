package com.bilidown.ui.controller;

import com.bilidown.core.model.DownloadTask;
import com.bilidown.core.model.TaskStatus;
import com.bilidown.downloader.DownloadManager;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.URL;
import java.util.ResourceBundle;

@Component
public class TaskController implements Initializable {

    @FXML private TableView<DownloadTask> taskTable;
    @FXML private TableColumn<DownloadTask, String> titleCol;
    @FXML private TableColumn<DownloadTask, String> authorCol;
    @FXML private TableColumn<DownloadTask, TaskStatus> statusCol;
    @FXML private TableColumn<DownloadTask, Double> progressCol;
    @FXML private TableColumn<DownloadTask, String> speedCol;
    @FXML private TableColumn<DownloadTask, String> formatCol;
    @FXML private TableColumn<DownloadTask, Void> actionCol;

    @FXML private Label totalLabel;
    @FXML private Label downloadingLabel;
    @FXML private Label completedLabel;
    @FXML private Label failedLabel;

    @Autowired private DownloadManager downloadManager;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        setupColumns();
        taskTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        taskTable.setFixedCellSize(46);
        taskTable.setItems(downloadManager.getTaskList());
        downloadManager.getTaskList().addListener((ListChangeListener<DownloadTask>) c -> {
            while (c.next()) {
                if (c.wasAdded()) {
                    c.getAddedSubList().forEach(t ->
                        t.statusProperty().addListener((obs, o, n) ->
                            Platform.runLater(this::updateStats)));
                }
            }
            updateStats();
        });
        downloadManager.getTaskList().forEach(t ->
            t.statusProperty().addListener((obs, o, n) ->
                Platform.runLater(this::updateStats)));
        updateStats();
    }

    private void setupColumns() {
        titleCol.setCellValueFactory(d -> d.getValue().titleProperty());
        titleCol.setCellFactory(col -> new TableCell<DownloadTask, String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setTooltip(null); }
                else {
                    setText(item);
                    setTooltip(new Tooltip(item));
                    setStyle("-fx-text-overrun: ellipsis;");
                }
            }
        });

        authorCol.setCellValueFactory(d -> d.getValue().authorProperty());

        statusCol.setCellValueFactory(d -> d.getValue().statusProperty());
        statusCol.setCellFactory(col -> new TableCell<DownloadTask, TaskStatus>() {
            @Override
            protected void updateItem(TaskStatus item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeIf(s -> s.startsWith("status-"));
                if (empty || item == null) { setText(null); }
                else {
                    setText(item.getLabel());
                    getStyleClass().add("status-" + item.name().toLowerCase());
                }
            }
        });

        progressCol.setCellValueFactory(d -> d.getValue().progressProperty().asObject());
        progressCol.setCellFactory(col -> new TableCell<DownloadTask, Double>() {
            private final ProgressBar pb = new ProgressBar(0);
            private final Label pctLabel = new Label("0%");
            private final HBox box = new HBox(6, pb, pctLabel);
            {
                pb.setPrefWidth(100);
                pb.setPrefHeight(10);
                pb.getStyleClass().add("progress-bar");
                box.setAlignment(Pos.CENTER_LEFT);
            }
            @Override
            protected void updateItem(Double item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setGraphic(null); }
                else {
                    pb.setProgress(item);
                    pctLabel.setText(String.format("%.0f%%", item * 100));
                    setGraphic(box);
                }
            }
        });

        speedCol.setCellValueFactory(d -> d.getValue().speedProperty());

        formatCol.setCellFactory(col -> new TableCell<DownloadTask, String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setText(null); return; }
                DownloadTask task = getTableView().getItems().get(getIndex());
                setText(task.getAudioFormat() != null ? task.getAudioFormat().getExtension().toUpperCase() : "--");
            }
        });

        actionCol.setCellFactory(col -> new TableCell<DownloadTask, Void>() {
            private final Button pauseBtn = new Button("暂停");
            private final Button resumeBtn = new Button("继续");
            private final Button retryBtn = new Button("重试");
            private final Button deleteBtn = new Button("删除");
            private final HBox box = new HBox(4);

            {
                pauseBtn.getStyleClass().addAll("btn-secondary", "btn-small");
                resumeBtn.getStyleClass().addAll("btn-secondary", "btn-small");
                retryBtn.getStyleClass().addAll("btn-secondary", "btn-small");
                deleteBtn.getStyleClass().addAll("btn-danger", "btn-small");

                pauseBtn.setOnAction(e -> {
                    DownloadTask t = getTableView().getItems().get(getIndex());
                    downloadManager.pauseTask(t);
                });
                resumeBtn.setOnAction(e -> {
                    DownloadTask t = getTableView().getItems().get(getIndex());
                    downloadManager.resumeTask(t);
                });
                retryBtn.setOnAction(e -> {
                    DownloadTask t = getTableView().getItems().get(getIndex());
                    downloadManager.retryTask(t);
                });
                deleteBtn.setOnAction(e -> {
                    DownloadTask t = getTableView().getItems().get(getIndex());
                    downloadManager.removeTask(t);
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                DownloadTask task = getTableView().getItems().get(getIndex());
                box.getChildren().clear();
                TaskStatus status = task.getStatus();
                if (status == TaskStatus.DOWNLOADING || status == TaskStatus.PARSING || status == TaskStatus.CONVERTING) {
                    box.getChildren().addAll(pauseBtn, deleteBtn);
                } else if (status == TaskStatus.PAUSED) {
                    box.getChildren().addAll(resumeBtn, deleteBtn);
                } else if (status == TaskStatus.FAILED) {
                    box.getChildren().addAll(retryBtn, deleteBtn);
                } else if (status == TaskStatus.COMPLETED) {
                    box.getChildren().add(deleteBtn);
                } else {
                    box.getChildren().add(deleteBtn);
                }
                // 监听状态变化以刷新按钮
                task.statusProperty().addListener((obs, old, newStatus) -> {
                    if (getIndex() >= 0 && getIndex() < getTableView().getItems().size()) {
                        updateItem(null, false);
                    }
                });
                setGraphic(box);
            }
        });
    }

    private void updateStats() {
        int total = downloadManager.getTaskList().size();
        long downloading = downloadManager.getTaskList().stream()
                .filter(t -> t.getStatus() == TaskStatus.DOWNLOADING || t.getStatus() == TaskStatus.PARSING
                        || t.getStatus() == TaskStatus.CONVERTING).count();
        long completed = downloadManager.getTaskList().stream()
                .filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
        long failed = downloadManager.getTaskList().stream()
                .filter(t -> t.getStatus() == TaskStatus.FAILED).count();
        totalLabel.setText("共 " + total + " 个任务");
        downloadingLabel.setText("下载中 " + downloading);
        completedLabel.setText("已完成 " + completed);
        failedLabel.setText("失败 " + failed);
    }

    @FXML
    public void onPauseAll() {
        downloadManager.getTaskList().stream()
                .filter(t -> t.getStatus() == TaskStatus.DOWNLOADING)
                .forEach(downloadManager::pauseTask);
    }

    @FXML
    public void onResumeAll() {
        downloadManager.getTaskList().stream()
                .filter(t -> t.getStatus() == TaskStatus.PAUSED)
                .forEach(downloadManager::resumeTask);
    }

    @FXML
    public void onClearCompleted() {
        downloadManager.getTaskList().removeIf(t -> t.getStatus() == TaskStatus.COMPLETED);
    }
}
