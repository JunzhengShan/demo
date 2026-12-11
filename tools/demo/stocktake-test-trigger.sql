-- Used only by the isolated Maven test schema.
DELIMITER //
CREATE TRIGGER d12_stocktake_fault BEFORE INSERT ON inv_stock_log
FOR EACH ROW
BEGIN
    IF NEW.business_type='STOCKTAKE' AND NEW.after_quantity=987.321 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='D12 synthetic stocktake movement fault';
    END IF;
END//
DELIMITER ;
