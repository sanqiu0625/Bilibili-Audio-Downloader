package com.bilidown.ui;

import com.bilidown.BiliDownApplication;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.stage.Stage;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

public class JavaFxApplication extends Application {

    private ConfigurableApplicationContext applicationContext;

    @Override
    public void init() throws Exception {
        // init() 在后台线程运行，Spring 在这里启动（JavaFX 线程还未开始）
        String[] args = getParameters().getRaw().toArray(new String[0]);
        applicationContext = new SpringApplicationBuilder(BiliDownApplication.class)
                .headless(false)
                .run(args);
    }

    @Override
    public void start(Stage primaryStage) throws Exception {
        applicationContext.getBean(StageInitializer.class).initialize(primaryStage);
    }

    @Override
    public void stop() throws Exception {
        applicationContext.close();
        Platform.exit();
    }
}
