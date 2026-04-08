package com.bilidown.ui;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;

@Component
public class StageInitializer {

    private static final Logger log = LoggerFactory.getLogger(StageInitializer.class);

    @Autowired
    private ApplicationContext applicationContext;

    public void initialize(Stage primaryStage) throws IOException {
        URL fxmlUrl = getClass().getResource("/fxml/main.fxml");
        if (fxmlUrl == null) throw new IOException("Cannot find /fxml/main.fxml");

        FXMLLoader loader = new FXMLLoader(fxmlUrl);
        loader.setCharset(StandardCharsets.UTF_8);

        // 使用 Spring 提供 Controller 实例（支持 @Autowired 注入）
        loader.setControllerFactory(applicationContext::getBean);

        Parent root = loader.load();

        Scene scene = new Scene(root, 960, 680);

        primaryStage.setTitle("Bilibili 音频下载器");
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(800);
        primaryStage.setMinHeight(560);
        primaryStage.show();

        log.info("Application UI started");
    }
}
