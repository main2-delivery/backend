-- V14: 같은 요청이 두 번 와도 한 번만 반영 (멱등 키)
--   화면이 모달을 열 때 요청 번호(UUID)를 만들어 Idempotency-Key 헤더로 보냄. 다시 보내도(재전송·다시 누름) 같은 번호
--   inbound.request_id      : 직접 입고·발주서 입고 (둘 다 입고 1장을 만듦)
--   stock_ledger.request_id : 실사·폐기 조정 (조정 1번 = 원장 1줄)
--   UNIQUE → 같은 번호는 한 줄만. 두 번째 요청은 새로 반영하지 않고 첫 번째 결과를 돌려줌
--   헤더 없이 온 요청·기존 줄은 NULL (UNIQUE 는 NULL 을 여러 개 허용)
ALTER TABLE inbound
    ADD COLUMN request_id VARCHAR(64) NULL,
    ADD UNIQUE KEY uk_inbound_request (request_id);

ALTER TABLE stock_ledger
    ADD COLUMN request_id VARCHAR(64) NULL,
    ADD UNIQUE KEY uk_stock_ledger_request (request_id);
