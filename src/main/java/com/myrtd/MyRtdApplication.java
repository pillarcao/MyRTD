package com.myrtd;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** MyRTD 应用入口。POC：Spring Boot 启动 → H2 自动加载 schema.sql + data.sql → REST 派工服务就绪。 */
@SpringBootApplication
public class MyRtdApplication {
    public static void main(String[] args) {
        SpringApplication.run(MyRtdApplication.class, args);
    }
}
