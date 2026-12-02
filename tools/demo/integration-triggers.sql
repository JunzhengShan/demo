-- 仅供从空库建立的 Maven 隔离测试库。
DELIMITER $$
CREATE TRIGGER d6_test_fail_movement BEFORE INSERT ON inv_stock_log FOR EACH ROW
BEGIN
  IF NEW.outbound_id IS NOT NULL AND NEW.before_quantity=7 AND EXISTS
    (SELECT 1 FROM inv_outbound o WHERE o.id=NEW.outbound_id AND o.purpose='D6_FAULT_LEDGER_SECOND') THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='D6 synthetic second movement failure';
  END IF;
END$$

CREATE TRIGGER d6_test_fail_status BEFORE UPDATE ON inv_outbound FOR EACH ROW
BEGIN
  IF NEW.status=1 AND NEW.review_comment='D6_FAULT_STATUS' THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='D6 synthetic final state failure';
  END IF;
END$$

CREATE TRIGGER d6_test_fail_audit BEFORE INSERT ON sys_operation_log FOR EACH ROW
BEGIN
  IF NEW.module_code='INVENTORY' AND NEW.operation_type='APPROVE_INBOUND' AND EXISTS
    (SELECT 1 FROM inv_inbound i WHERE i.id=NEW.business_id AND i.source_description='D6_FAULT_SUCCESS_AUDIT') THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='D6 synthetic success audit failure';
  END IF;
END$$
DELIMITER ;

