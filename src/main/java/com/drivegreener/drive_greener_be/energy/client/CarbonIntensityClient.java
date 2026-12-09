package com.drivegreener.drive_greener_be.energy.client;

import com.drivegreener.drive_greener_be.energy.dto.external.GenerationIntervalDto;
import com.drivegreener.drive_greener_be.energy.dto.external.GenerationResponseDto;
import com.drivegreener.drive_greener_be.energy.exception.CarbonIntensityApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Component
public class CarbonIntensityClient {
    private static final DateTimeFormatter API_TIMESTAMP = DateTimeFormatter
            .ofPattern("uuuu-MM-dd'T'HH:mm'Z'", Locale.ROOT)
            .withZone(ZoneOffset.UTC);

    private final RestClient restClient;

    public CarbonIntensityClient(@Value("${carbon-intensity.api.base-url}") String baseUrl) {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    public List<GenerationIntervalDto> getGenerationMix(Instant from, Instant to) {
        if (from == null || to == null || !from.truncatedTo(ChronoUnit.MINUTES)
                .isBefore(to.truncatedTo(ChronoUnit.MINUTES))) {
            throw new IllegalArgumentException("From and to must form an increasing range at minute precision");
        }

        GenerationResponseDto response;
        try {
            response = restClient.get()
                    .uri(builder -> builder.pathSegment("generation", API_TIMESTAMP.format(from),
                            API_TIMESTAMP.format(to)).build())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(GenerationResponseDto.class);
        } catch (RestClientResponseException exception) {
            throw new CarbonIntensityApiException(
                    "Carbon Intensity API returned HTTP " + exception.getStatusCode().value(), exception);
        } catch (ResourceAccessException exception) {
            throw new CarbonIntensityApiException("Could not reach Carbon Intensity API", exception);
        } catch (RestClientException exception) {
            throw new CarbonIntensityApiException("Could not read the Carbon Intensity API response", exception);
        }

        if (response == null || response.data() == null) {
            throw new CarbonIntensityApiException("Carbon Intensity API response is missing the data array");
        }

        for (GenerationIntervalDto interval : response.data()) {
            if (interval == null || interval.from() == null || interval.to() == null
                    || !interval.from().isBefore(interval.to()) || interval.generationmix() == null) {
                throw new CarbonIntensityApiException("Carbon Intensity API returned an invalid generation interval");
            }
            if (interval.generationmix().stream()
                    .anyMatch(mix -> mix == null || mix.fuel() == null || mix.perc() == null)) {
                throw new CarbonIntensityApiException("Carbon Intensity API returned an invalid fuel mix entry");
            }
        }

        return response.data().stream()
                .filter(interval -> !interval.from().isBefore(from) && !interval.to().isAfter(to))
                .sorted(Comparator.comparing(GenerationIntervalDto::from))
                .toList();
    }
}
