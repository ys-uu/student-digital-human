SET NAMES utf8mb4;
USE `ai_tutor`;

SET @recommendation_event_ddl = IF(
  EXISTS(SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'track_event' AND column_name = 'session_id'),
  'DO 0',
  'ALTER TABLE track_event ADD COLUMN session_id CHAR(36) DEFAULT NULL'
);
PREPARE recommendation_event_stmt FROM @recommendation_event_ddl;
EXECUTE recommendation_event_stmt;
DEALLOCATE PREPARE recommendation_event_stmt;

SET @recommendation_window_index_ddl = IF(
  EXISTS(SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'track_event' AND index_name = 'idx_track_target_time'),
  'DO 0',
  'ALTER TABLE track_event ADD KEY idx_track_target_time (target_type, create_time, id)'
);
PREPARE recommendation_window_index_stmt FROM @recommendation_window_index_ddl;
EXECUTE recommendation_window_index_stmt;
DEALLOCATE PREPARE recommendation_window_index_stmt;
