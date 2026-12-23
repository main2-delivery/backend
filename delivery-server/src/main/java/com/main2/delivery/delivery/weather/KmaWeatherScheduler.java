package com.main2.delivery.delivery.weather;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 기상청 실황을 주기적으로 받아 WeatherSettings에 넘김 (#127)
// 자동 모드면 바로 지금 날씨가 되고, 관리자가 직접 골라 둔 동안(수동)은 받아만 둠
// 서버가 켜지자마자 한 번 + 이후 주기마다 (실황은 1시간에 한 번 바뀌어서 10분이면 충분)
@Slf4j
@Component
@RequiredArgsConstructor
public class KmaWeatherScheduler {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");   // 서버 시간대와 상관없이 기상청 발표 시각은 한국 시간

    private final KmaWeatherClient kmaWeatherClient;
    private final WeatherSettings weatherSettings;

    @EventListener(ApplicationReadyEvent.class)
    public void onStart() {
        if (!kmaWeatherClient.hasKey()) {
            log.info("kma.service-key 가 비어 있어 실제 날씨를 받지 않음 (관리자가 고른 날씨만 씀)");
            return;
        }
        refresh();
    }

    @Scheduled(fixedDelayString = "${kma.refresh-ms:600000}", initialDelayString = "${kma.refresh-ms:600000}")
    public void refresh() {
        LocalDateTime now = LocalDateTime.now(SEOUL);
        Optional<Weather> observed = kmaWeatherClient.fetch(now);
        if (observed.isEmpty()) {
            return;   // 키 없음·실패: 날씨를 바꾸지 않음 (마지막 값 유지)
        }
        Weather before = weatherSettings.current();
        weatherSettings.observe(observed.get(), now);
        if (before != weatherSettings.current()) {
            log.info("실제 날씨 반영 {} → {}", before, weatherSettings.current());
        }
    }
}
