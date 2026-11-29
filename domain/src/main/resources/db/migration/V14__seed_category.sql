-- 카테고리 기초 데이터 (1차/2차 공통)
-- 카테고리 관리 API는 만들지 않음 — 거의 바뀌지 않는 기준 데이터라 Flyway로 관리
-- 추가/변경이 필요하면 새 V 파일로 INSERT/UPDATE
INSERT INTO category (name, parent_id, created_at, created_by, updated_at, updated_by)
VALUES ('아우터', NULL, NOW(6), 'SYSTEM', NOW(6), 'SYSTEM'),
       ('상의',   NULL, NOW(6), 'SYSTEM', NOW(6), 'SYSTEM'),
       ('하의',   NULL, NOW(6), 'SYSTEM', NOW(6), 'SYSTEM'),
       ('원피스', NULL, NOW(6), 'SYSTEM', NOW(6), 'SYSTEM');
