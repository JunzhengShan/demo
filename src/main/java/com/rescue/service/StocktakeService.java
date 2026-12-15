package com.rescue.service;

import com.rescue.common.Input;
import com.rescue.common.Problem;
import com.rescue.mapper.InventoryMapper;
import com.rescue.mapper.SystemMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class StocktakeService {
    private final JdbcClient db;
    private final InventoryMapper inventory;
    private final SystemMapper users;
    private final Clock clock;
    private final AuditService audit;
    private final int warningDays;

    public StocktakeService(DataSource source, InventoryMapper inventory, SystemMapper users, Clock inventoryClock,
                            AuditService audit, @Value("${rescue.inventory.warning-days:30}") int warningDays) {
        db = JdbcClient.create(source);
        this.inventory = inventory;
        this.users = users;
        clock = inventoryClock;
        this.audit = audit;
        if (warningDays < 1 || warningDays > 365) throw new IllegalArgumentException("库存临期阈值须为1至365天");
        this.warningDays = warningDays;
    }

    public record Sheet(long id,long materialId,long snapshotMovement,String status,long createdBy) {}
    public record Line(long batchId,BigDecimal bookQuantity,BigDecimal actualQuantity,BigDecimal currentQuantity) {}
    public record CountValue(long batchId,BigDecimal quantity) {}

    public List<Map<String,Object>> alerts(Long material,Long category,Long batch,LocalDate from,LocalDate to,
                                          Boolean low, int page) {
        LocalDate today = LocalDate.now(clock);
        if (from != null && to != null && from.isAfter(to)) throw Problem.invalid("开始日期不能晚于结束日期");
        return db.sql("""
            WITH quantities AS (
                SELECT material_id,SUM(remaining_quantity) total,
                       SUM(CASE WHEN expiry_date IS NULL OR expiry_date>=:today THEN remaining_quantity ELSE 0 END) available,
                       SUM(CASE WHEN expiry_date<:today THEN remaining_quantity ELSE 0 END) expired
                FROM inv_batch GROUP BY material_id
            )
            SELECT m.id AS material_id,m.material_name,m.category_id,c.item_label AS category_name,
                   m.safety_stock,COALESCE(q.total,0) AS total,COALESCE(q.available,0) AS available,
                   COALESCE(q.expired,0) AS expired,COALESCE(q.available,0)<m.safety_stock AS low_stock,
                   b.id AS batch_id,b.batch_no,b.remaining_quantity,b.expiry_date,
                   CASE WHEN b.id IS NULL THEN NULL WHEN b.expiry_date<:today THEN 'EXPIRED'
                        WHEN b.expiry_date=:today THEN 'DUE'
                        WHEN b.expiry_date<=:threshold THEN 'NEAR' ELSE 'NORMAL' END AS expiry_status
            FROM inv_material m JOIN sys_dict_item c ON c.id=m.category_id
              LEFT JOIN quantities q ON q.material_id=m.id
              LEFT JOIN inv_batch b ON b.material_id=m.id AND b.remaining_quantity>0
            WHERE m.status=1 AND (:material IS NULL OR m.id=:material) AND (:category IS NULL OR m.category_id=:category)
              AND (:batch IS NULL OR b.id=:batch) AND (:from IS NULL OR b.expiry_date>=:from)
              AND (:to IS NULL OR b.expiry_date<=:to)
              AND (:low IS NULL OR (COALESCE(q.available,0)<m.safety_stock)=:low)
            ORDER BY low_stock DESC,b.expiry_date IS NULL,b.expiry_date,m.id,b.id LIMIT 51 OFFSET :offset
            """).param("today",today).param("threshold",today.plusDays(warningDays))
            .param("material",material).param("category",category).param("batch",batch)
            .param("from",from).param("to",to).param("low",low).param("offset",offset(page)).query(V2Rows.MAP).list();
    }

    public List<Map<String,Object>> list(int page) {
        return db.sql("""
            SELECT s.*,m.material_name,u.nickname AS creator,r.nickname AS reviewer
            FROM inv_stocktake s JOIN inv_material m ON m.id=s.material_id JOIN sys_user u ON u.id=s.created_by
            LEFT JOIN sys_user r ON r.id=s.reviewed_by ORDER BY s.id DESC LIMIT 51 OFFSET ?
            """).param(offset(page)).query(V2Rows.MAP).list();
    }

    public Map<String,Object> read(long id) {
        var header = db.sql("""
            SELECT s.*,m.material_name,u.nickname AS creator,r.nickname AS reviewer
            FROM inv_stocktake s JOIN inv_material m ON m.id=s.material_id JOIN sys_user u ON u.id=s.created_by
            LEFT JOIN sys_user r ON r.id=s.reviewed_by WHERE s.id=?
            """).param(id).query(V2Rows.MAP).optional().orElseThrow(() -> Problem.missing("盘点单不存在"));
        var lines = db.sql("""
             SELECT l.*,b.batch_no,l.actual_quantity-l.book_quantity AS difference
             FROM inv_stocktake_line l JOIN inv_batch b ON b.id=l.batch_id WHERE l.stocktake_id=? ORDER BY l.batch_id
             """).param(id).query(V2Rows.MAP).list();
        return Map.of("sheet",header,"lines",lines);
    }

    public long create(long actor,long material) {
        lockAdmin(actor,"inventory:material:manage");
        lockMaterial(material);
        db.sql("INSERT INTO inv_stocktake(material_id,snapshot_movement,created_by) VALUES (?,?,?)")
            .params(material,version(material),actor).update();
        long id = db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single();
        int lines = db.sql("""
            INSERT INTO inv_stocktake_line(stocktake_id,batch_id,material_id,book_quantity,expiry_date)
            SELECT ?,id,material_id,remaining_quantity,expiry_date FROM inv_batch WHERE material_id=?
            """).params(id,material).update();
        if (lines == 0) throw Problem.conflict("该物资暂无已登记批次，请先核验并按入库流程建批");
        event(actor,"CREATE_STOCKTAKE",id);
        return id;
    }

    public void count(long actor,long id,long batch,BigDecimal quantity) {
        lockAdmin(actor,"inventory:material:manage");
        Sheet sheet = sheet(id,true);
        requireDraft(actor,sheet);
        int rows = db.sql("UPDATE inv_stocktake_line SET actual_quantity=? WHERE stocktake_id=? AND batch_id=?")
            .params(InventoryService.quantity(quantity,true),id,batch).update();
        if (rows == 0) throw Problem.missing("该批次不在盘点快照内");
        event(actor,"COUNT_STOCKTAKE_BATCH",id);
    }

    public void submit(long actor,long id) {
        lockAdmin(actor,"inventory:material:manage");
        Sheet sheet = sheet(id,true);
        requireDraft(actor,sheet);
        if (db.sql("SELECT EXISTS(SELECT 1 FROM inv_stocktake_line WHERE stocktake_id=? AND actual_quantity IS NULL)")
            .param(id).query(Boolean.class).single()) throw Problem.conflict("请填写所有批次实盘数量");
        db.sql("UPDATE inv_stocktake SET status='SUBMITTED' WHERE id=?").param(id).update();
        event(actor,"SUBMIT_STOCKTAKE",id);
    }

    /** Save one draft atomically, so an invalid/stale batch never leaves a partially saved count. */
    public void countAll(long actor,long id,List<CountValue> values) {
        if (values == null || values.isEmpty() || values.size() > 5000) throw Problem.invalid("请填写1至5000条实盘数量");
        var seen = new java.util.HashSet<Long>();
        for (CountValue value : values) {
            if (value == null || value.batchId() <= 0 || !seen.add(value.batchId())) throw Problem.invalid("盘点批次无效或重复");
            InventoryService.quantity(value.quantity(),true);
        }
        lockAdmin(actor,"inventory:material:manage");
        Sheet sheet = sheet(id,true);
        requireDraft(actor,sheet);
        for (CountValue value : values) {
            int changed = db.sql("UPDATE inv_stocktake_line SET actual_quantity=? WHERE stocktake_id=? AND batch_id=?")
                .params(InventoryService.quantity(value.quantity(),true),id,value.batchId()).update();
            if (changed != 1) throw Problem.missing("该批次不在盘点快照内，未保存本次修改");
        }
        event(actor,"COUNT_STOCKTAKE_BATCHES",id);
    }

    public void review(long actor,long id,boolean approved,String note) {
        lockAdmin(actor,"inventory:material:manage");
        Sheet original = sheet(id,false);
        lockMaterial(original.materialId());
        Sheet sheet = sheet(id,true);
        if (sheet.createdBy() == actor) throw Problem.forbidden("盘点必须由另一管理员审核");
        if (!"SUBMITTED".equals(sheet.status())) throw Problem.conflict("盘点单已处理或尚未提交");
        String reason = approved ? Input.optional(note,1000,"审核说明") : Input.text(note,1000,"驳回原因");
        if (approved) {
            if (sheet.snapshotMovement() != version(sheet.materialId())) throw stale();
            var lines = db.sql("""
                SELECT l.batch_id,l.book_quantity,l.actual_quantity,b.remaining_quantity AS current_quantity
                FROM inv_stocktake_line l JOIN inv_batch b ON b.id=l.batch_id
                WHERE l.stocktake_id=? ORDER BY l.batch_id FOR UPDATE
                """).param(id).query(Line.class).list();
            var now = LocalDateTime.now(clock);
            for (Line line : lines) {
                if (line.bookQuantity().compareTo(line.currentQuantity()) != 0 || line.actualQuantity() == null) throw stale();
                BigDecimal delta = line.actualQuantity().subtract(line.bookQuantity());
                if (delta.signum() == 0) continue;
                db.sql("UPDATE inv_batch SET remaining_quantity=?,counted_increase=counted_increase+? WHERE id=?")
                    .params(line.actualQuantity(),delta.max(BigDecimal.ZERO),line.batchId()).update();
                db.sql("""
                    INSERT INTO inv_stock_log(material_id,batch_id,business_type,business_id,change_quantity,
                        before_quantity,after_quantity,operator_id,created_at,stocktake_id)
                    VALUES (?,?,'STOCKTAKE',?,?,?,?,?,?,?)
                    """).params(sheet.materialId(),line.batchId(),id,delta,line.bookQuantity(),line.actualQuantity(),actor,now,id).update();
            }
        }
        db.sql("UPDATE inv_stocktake SET status=?,reviewed_by=?,reviewed_at=?,review_note=? WHERE id=?")
            .params(approved ? "APPROVED" : "REJECTED",actor,LocalDateTime.now(clock),reason,id).update();
        event(actor,approved ? "APPROVE_STOCKTAKE" : "REJECT_STOCKTAKE",id);
    }

    private void lockAdmin(long actor,String permission) {
        if (Accounts.requireUser(users.lockUser(actor)).status() != 1 ||
            users.authorities(actor).stream().noneMatch(a -> "ADMIN".equals(a.roleCode()) && permission.equals(a.permissionCode())))
            throw Problem.forbidden("需要有效的库存管理权限");
    }

    private void lockMaterial(long id) {
        if (inventory.lockMaterial(id) == null) throw Problem.missing("物资不存在");
    }

    private long version(long material) {
        return db.sql("SELECT COALESCE(MAX(id),0) FROM inv_stock_log WHERE material_id=?").param(material).query(Long.class).single();
    }

    private Sheet sheet(long id,boolean lock) {
        return db.sql("SELECT id,material_id,snapshot_movement,status,created_by FROM inv_stocktake WHERE id=?" + (lock ? " FOR UPDATE" : ""))
             .param(id).query(Sheet.class).optional().orElseThrow(() -> Problem.missing("盘点单不存在"));
    }

    private void requireDraft(long actor,Sheet sheet) {
        if (sheet.createdBy() != actor) throw Problem.forbidden("只有盘点发起人可以编辑或提交");
        if (!"DRAFT".equals(sheet.status())) throw Problem.conflict("盘点单已提交");
    }

    private int offset(int page) {
        if (page < 1 || page > 10000) throw Problem.invalid("页码无效");
        return (page-1)*50;
    }

    private Problem stale() { return Problem.conflict("快照后发生库存变动，请驳回旧单并重新盘点"); }
    private void event(long actor,String action,long id) { audit.success(actor,"INVENTORY",action,"INV_STOCKTAKE",id); }
}
