-- 仅用于隔离回归库，用于核验库存与捐赠状态回滚。
DELIMITER $$
CREATE TRIGGER d10_test_fail_donation BEFORE INSERT ON don_history FOR EACH ROW
BEGIN
    IF NEW.event_code='INBOUND_COMPLETE' AND NEW.note='D10_TEST_ROLLBACK_LINK' THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='D10 synthetic donation history failed';
    END IF;
END$$
DELIMITER ;
