package com.bilidown;

import com.bilidown.ui.JavaFxApplication;
import javafx.application.Application;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class BiliDownApplication {

    public static void main(String[] args) {
        // 直接启动 JavaFX，Spring 在 JavaFxApplication.init() 中启动
        Application.launch(JavaFxApplication.class, args);
    }
}
