package com.drivegreener.drive_greener_be;

import com.drivegreener.drive_greener_be.charger.repository.ChargerRepository;
import com.drivegreener.drive_greener_be.reservation.repository.ReservationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
class DriveGreenerBeApplicationTests {
	@MockitoBean
	ChargerRepository chargers;

	@MockitoBean
	ReservationRepository reservations;

	@Test
	void contextLoads() {
	}

	@Test
	void servesHealthCheckWithoutADatabase(@Autowired WebApplicationContext context) throws Exception {
		MockMvcBuilders.webAppContextSetup(context).build().perform(get("/api/health"))
				.andExpect(status().isOk())
				.andExpect(content().string(""))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
				.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
	}

}
