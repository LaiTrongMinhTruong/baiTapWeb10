package vn.iotstar.baitapweb10;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BaiTapWeb10Application {

    public static void main(String[] args) {
        SpringApplication.run(BaiTapWeb10Application.class, args);
    }
}
