package com.main2.delivery.delivery.weather;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import lombok.extern.slf4j.Slf4j;

// 기상청 초단기실황 API로 지금 날씨 읽기 (#127). 공공데이터포털 "기상청_단기예보 조회서비스"
// 시연 지역(안양 명학역) 격자 nx=59, ny=123 하나만 봄
// 강수 형태(PTY) + 1시간 강수량(RN1) → Weather
//   PTY 0 없음 → 맑음 / 1 비, 5 빗방울 → 비 / 2 비·눈, 3 눈, 6 빗방울·눈날림, 7 눈날림 → 눈
//   1시간 강수량이 기준(기본 30mm) 이상이면 폭우·폭설(운행 중지)
// 키가 없거나 호출이 실패하면 empty → 날씨를 바꾸지 않음. 원인은 로그에 (TmapRouteProvider와 같은 방식)
@Slf4j
@Component
public class KmaWeatherClient {

    private static final String URL = "https://apis.data.go.kr/1360000/VilageFcstInfoService_2.0/getUltraSrtNcst";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH00");
    private static final int PUBLISH_DELAY_MINUTES = 40;   // 정시 관측값이 API에 올라오기까지 여유

    private final String serviceKey;
    private final int nx;
    private final int ny;
    private final double stormMm;
    private final RestClient restClient;

    public KmaWeatherClient(@Value("${kma.service-key:}") String serviceKey,
            @Value("${kma.nx:59}") int nx,
            @Value("${kma.ny:123}") int ny,
            @Value("${kma.storm-mm-per-hour:30}") double stormMm) {
        this.serviceKey = serviceKey;
        this.nx = nx;
        this.ny = ny;
        this.stormMm = stormMm;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public boolean hasKey() {
        return !serviceKey.isBlank();
    }

    // now(한국 시간) 기준 가장 최근 정시 실황
    public Optional<Weather> fetch(LocalDateTime now) {
        if (!hasKey()) {
            return Optional.empty();
        }
        // 정시 관측이 40분쯤 뒤에 올라옴 → 40분 전 시각의 정시를 요청 (예: 10:39 → 09시, 10:41 → 10시, 00:20 → 전날 23시)
        LocalDateTime base = now.minusMinutes(PUBLISH_DELAY_MINUTES);
        try {
            KmaNowcastResponse response = restClient.get()
                    .uri(uri(base))
                    .retrieve()
                    .body(KmaNowcastResponse.class);
            if (response == null || response.items().isEmpty()) {
                log.warn("기상청 실황 응답 이상 base={} : {}", base, response == null ? "빈 응답" : response.resultMessage());
                return Optional.empty();
            }
            return Optional.of(toWeather(response.items()));
        } catch (RuntimeException e) {
            // 키 오류면 기상청이 JSON 대신 XML 에러를 보내서 변환 실패로도 옴
            log.warn("기상청 실황 호출 실패 base={} : {}", base, e.getMessage());
            return Optional.empty();
        }
    }

    // 주소를 직접 만듦: 공공데이터포털 키에 + / = 가 섞여 있어서 한 번만, 정확히 인코딩해야 함
    // (UriBuilder에 맡기면 + 를 그대로 두어 서버가 공백으로 읽음 → 인증 실패). 키는 포털의 "Decoding" 키를 넣음
    private URI uri(LocalDateTime base) {
        String query = "serviceKey=" + URLEncoder.encode(serviceKey, StandardCharsets.UTF_8)
                + "&pageNo=1&numOfRows=10&dataType=JSON"
                + "&base_date=" + base.format(DATE)
                + "&base_time=" + base.format(HOUR)
                + "&nx=" + nx + "&ny=" + ny;
        return URI.create(URL + "?" + query);
    }

    private Weather toWeather(List<KmaNowcastResponse.Item> items) {
        int pty = 0;
        double rainMm = 0;
        for (KmaNowcastResponse.Item item : items) {
            if ("PTY".equals(item.getCategory())) {
                pty = (int) parse(item.getObsrValue());
            } else if ("RN1".equals(item.getCategory())) {
                rainMm = parse(item.getObsrValue());
            }
        }
        if (pty == 0) {
            return Weather.CLEAR;
        }
        if (rainMm >= stormMm) {
            return Weather.STORM;
        }
        if (pty == 1 || pty == 5) {
            return Weather.RAIN;
        }
        return Weather.SNOW;   // 2, 3, 6, 7 (눈이 섞임)
    }

    // 관측값은 문자열. "강수없음" 같은 글자나 빈 값이면 0
    private double parse(String value) {
        try {
            return Double.parseDouble(value.trim());
        } catch (RuntimeException e) {
            return 0;
        }
    }
}
