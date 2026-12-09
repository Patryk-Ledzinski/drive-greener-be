package com.drivegreener.drive_greener_be;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
class DriveGreenerBeApplicationTests {

	@Test
	void contextLoads() {
	}

}
