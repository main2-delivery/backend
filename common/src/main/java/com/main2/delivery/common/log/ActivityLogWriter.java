package com.main2.delivery.common.log;

import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

// 행동 로그 저장 (#69). 생산자-소비자 구조
//   생산자: 요청 스레드들 → 크기 제한 큐에 offer (꽉 차면 버리고 개수만 셈, 절대 안 기다림)
//   소비자: 전용 스레드 1개 → 1초마다 최대 500건씩 꺼내 batch INSERT 1번
// 스케줄러 공용 스레드(기본 1개)를 쓰지 않음: SSE 하트비트·결제 스케줄러와 같이 밀리지 않게
// SYNC 모드면 요청 스레드에서 바로 INSERT (응답 시간 비교용)
@Slf4j
@Component
@ConditionalOnExpression("'${ddip.log.mode:OFF}' != 'OFF'")
public class ActivityLogWriter {

    private static final int QUEUE_CAPACITY = 10_000;
    private static final int BATCH_SIZE = 500;
    private static final String INSERT_SQL =
            "INSERT INTO user_activity_log (user_id, activity_type, target_id, detail, occurred_at) VALUES (?, ?, ?, ?, ?)";

    private final JdbcTemplate jdbcTemplate;
    private final LogMode mode;
    private final BlockingQueue<ActivityRecord> queue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
    private final AtomicLong dropped = new AtomicLong();   // 여러 요청 스레드가 같이 올려서 Atomic
    private final ScheduledExecutorService flusher;

    public ActivityLogWriter(JdbcTemplate jdbcTemplate, @Value("${ddip.log.mode:OFF}") LogMode mode) {
        this.jdbcTemplate = jdbcTemplate;
        this.mode = mode;
        this.flusher = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "activity-log-writer");
            thread.setDaemon(true);   // 서버 종료를 막지 않게
            return thread;
        });
        this.flusher.scheduleWithFixedDelay(() -> flush(), 1, 1, TimeUnit.SECONDS);
    }

    // 요청 스레드에서 부름
    public void write(ActivityRecord record) {
        if (mode == LogMode.SYNC) {
            insert(List.of(record));
            return;
        }
        if (!queue.offer(record)) {
            long count = dropped.incrementAndGet();
            if (count % 1_000 == 1) {
                log.warn("행동 로그 큐가 가득 차서 버림. 지금까지 {}건", count);
            }
        }
    }

    // 전용 스레드에서 1초마다
    // 예외가 밖으로 새면 ScheduledExecutorService가 이후 실행을 영원히 멈춤 → 반드시 여기서 잡음
    private void flush() {
        try {
            List<ActivityRecord> batch = new ArrayList<>(BATCH_SIZE);
            while (queue.drainTo(batch, BATCH_SIZE) > 0) {
                insert(batch);
                batch.clear();
            }
        } catch (RuntimeException e) {
            log.warn("행동 로그 저장 실패 (이번 묶음은 버림) : {}", e.getMessage());
        }
    }

    private void insert(List<ActivityRecord> records) {
        jdbcTemplate.batchUpdate(INSERT_SQL, records, records.size(), (statement, record) -> {
            statement.setLong(1, record.userId());
            statement.setString(2, record.type().name());
            if (record.targetId() == null) {
                statement.setNull(3, Types.BIGINT);
            } else {
                statement.setLong(3, record.targetId());
            }
            statement.setString(4, record.detail());
            statement.setTimestamp(5, Timestamp.valueOf(record.occurredAt()));
        });
    }

    // 서버 종료: 스레드를 멈추고 큐에 남은 것 저장
    @PreDestroy
    public void shutdown() {
        flusher.shutdown();
        try {
            flusher.awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        flush();
    }
}