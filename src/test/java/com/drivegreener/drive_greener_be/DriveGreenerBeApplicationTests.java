package com.drivegreener.drive_greener_be;

import com.drivegreener.drive_greener_be.charger.repository.ChargerRepository;
import com.drivegreener.drive_greener_be.reservation.repository.ReservationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(properties = "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
class DriveGreenerBeApplicationTests {
	@MockitoBean
	ChargerRepository chargers;

	@MockitoBean
	ReservationRepository reservations;

	@Test
	void contextLoads() {
	}

}
