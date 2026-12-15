package com.rescue.service;

import com.rescue.common.Input;
import com.rescue.common.Problem;
import com.rescue.mapper.SystemMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class ServiceSchedule {
    private final JdbcClient db;
    private final SystemMapper users;
    private final Eligibility eligibility;
    private final AuditService audit;
    private final Clock clock;

    public ServiceSchedule(DataSource data, SystemMapper users, Eligibility eligibility, AuditService audit, Clock inventoryClock) {
        db = JdbcClient.create(data);
        this.users = users;
        this.eligibility = eligibility;
        this.audit = audit;
        clock = inventoryClock;
    }

    public record Assignment(String title, String roleName, LocalDateTime startsAt, LocalDateTime endsAt,
                             Integer capacity, String content, String location) {}
    public record Task(long id, LocalDateTime startsAt, LocalDateTime endsAt, int capacity, String status) {}
    public record Booking(long id, long taskId, long userId, String status, LocalDateTime checkedInAt,
                          LocalDateTime checkedOutAt, Integer minutes) {}

    public List<Map<String, Object>> tasks(long actor,boolean admin, LocalDate from, LocalDate to, String role, int page, String scope) {
        if (!admin) eligibility.requireVolunteer(actor);
        if (from != null && to != null && from.isAfter(to)) throw Problem.invalid("开始日期不能晚于结束日期");
        if (!List.of("all","upcoming","finished","booked").contains(scope)) throw Problem.invalid("任务范围无效");
        StringBuilder sql = new StringBuilder("""
            SELECT t.*, t.capacity-(SELECT COUNT(*) FROM vol_service_booking b
                       WHERE b.task_id=t.id AND b.status='BOOKED') AS remaining,
                   (SELECT mine.status FROM vol_service_booking mine WHERE mine.task_id=t.id AND mine.user_id=:actor) AS own_status,
                   :now AS server_time
            FROM vol_service_task t WHERE 1=1
            """);
        if (!admin) sql.append(" AND t.status='PUBLISHED'");
        if ("upcoming".equals(scope)) sql.append(" AND t.starts_at>:now AND t.status<>'CANCELLED'");
        if ("finished".equals(scope)) sql.append(" AND t.ends_at<:now");
        if ("booked".equals(scope)) sql.append(" AND EXISTS(SELECT 1 FROM vol_service_booking mine WHERE mine.task_id=t.id AND mine.user_id=:actor AND mine.status='BOOKED')");
        if (from != null) sql.append(" AND t.starts_at>=:from");
        if (to != null) sql.append(" AND t.starts_at<:until");
        if (role != null && !role.isBlank()) sql.append(" AND t.role_name LIKE CONCAT('%',:role,'%')");
        sql.append("upcoming".equals(scope) ? " ORDER BY t.starts_at,t.id LIMIT 51 OFFSET :offset" : " ORDER BY t.starts_at DESC,t.id DESC LIMIT 51 OFFSET :offset");
        return db.sql(sql.toString()).param("from", from).param("until", to == null ? null : to.plusDays(1))
            .param("role", role).param("actor",actor).param("now",now()).param("offset", offset(page)).query(V2Rows.MAP).list();
    }

    public void save(long actor, Long id, Assignment value) {
        lockActor(actor, false);
        var start = value.startsAt();
        var end = value.endsAt();
        if (start == null || end == null || !end.isAfter(start) || end.isAfter(start.plusDays(1))
                || !start.isAfter(now()) || value.capacity() == null || value.capacity() < 1 || value.capacity() > 500) {
            throw Problem.invalid("任务须在未来开始，时长最多24小时，人数为1至500");
        }
        if (id != null) {
            Task old = task(id);
            if ("CANCELLED".equals(old.status()) || !old.startsAt().isAfter(now())) throw Problem.conflict("任务不能修改");
            int booked = count(id);
            if (booked > value.capacity()) throw Problem.conflict("需求人数不能低于已报名人数");
            if (booked > 0 && (!start.equals(old.startsAt()) || !end.equals(old.endsAt()))) {
                throw Problem.conflict("已有报名的任务不能改期，请取消并发布新任务");
            }
        }
        String fields = "title=:title,role_name=:role,starts_at=:start,ends_at=:end,capacity=:cap,content=:content,location=:location";
        String sql = id == null ? "INSERT INTO vol_service_task SET "+fields+",created_by=:actor"
            : "UPDATE vol_service_task SET "+fields+" WHERE id=:id";
        db.sql(sql).param("title", Input.text(value.title(),100,"任务名称")).param("role", Input.text(value.roleName(),80,"岗位"))
            .param("start",start).param("end",end).param("cap",value.capacity())
            .param("content",Input.text(value.content(),4000,"工作内容")).param("location",Input.text(value.location(),255,"服务地点"))
            .param("actor",actor).param("id",id).update();
        event(actor, id == null ? "CREATE_TASK" : "UPDATE_TASK", "VOL_SERVICE_TASK",
            id == null ? db.sql("SELECT LAST_INSERT_ID()").query(Long.class).single() : id);
    }

    public void state(long actor, long id, boolean publish) {
        lockActor(actor,false);
        Task task = task(id);
        if (!task.startsAt().isAfter(now()) || "CANCELLED".equals(task.status())
                || (publish && !"DRAFT".equals(task.status()))) throw Problem.conflict("任务状态已变化");
        db.sql("UPDATE vol_service_task SET status=? WHERE id=?").params(publish ? "PUBLISHED" : "CANCELLED",id).update();
        if (!publish) db.sql("UPDATE vol_service_booking SET status='CANCELLED' WHERE task_id=?").param(id).update();
        event(actor,publish ? "PUBLISH_TASK" : "CANCEL_TASK","VOL_SERVICE_TASK",id);
    }

    public void book(long actor, long id, boolean cancel) {
        lockActor(actor,true);
        Task task = task(id);
        if (!"PUBLISHED".equals(task.status()) || !task.startsAt().isAfter(now())) throw Problem.conflict("报名窗口已关闭");
        Booking booking = db.sql("SELECT * FROM vol_service_booking WHERE task_id=? AND user_id=?")
            .params(id,actor).query(Booking.class).optional().orElse(null);
        boolean booked = booking != null && "BOOKED".equals(booking.status());
        if (cancel != booked) throw Problem.conflict(cancel ? "无有效报名" : "请勿重复报名");
        if (!cancel) {
            if (count(id) >= task.capacity()) throw Problem.conflict("任务名额已满");
            boolean overlaps = db.sql("""
                SELECT EXISTS(SELECT 1 FROM vol_service_booking b JOIN vol_service_task t ON t.id=b.task_id
                    WHERE b.user_id=? AND b.status='BOOKED' AND t.status='PUBLISHED'
                    AND t.starts_at<? AND t.ends_at>?)
                """).params(actor,task.endsAt(),task.startsAt()).query(Boolean.class).single();
            if (overlaps) throw Problem.conflict("与已报名任务时间重叠");
        }
        if (booking == null) {
            db.sql("INSERT INTO vol_service_booking(task_id,user_id) VALUES (?,?)").params(id,actor).update();
        } else {
            db.sql("UPDATE vol_service_booking SET status=?,booked_at=CURRENT_TIMESTAMP(3) WHERE id=?")
                .params(cancel ? "CANCELLED" : "BOOKED",booking.id()).update();
        }
        event(actor,cancel ? "CANCEL_BOOKING" : "BOOK_TASK","VOL_SERVICE_TASK",id);
    }

    public void attendance(long actor, long bookingId, boolean out) {
        lockActor(actor,true);
        Booking b = liveBooking(bookingId);
        if (b.userId() != actor) throw Problem.missing("报名记录不存在");
        Task task = task(b.taskId());
        b = liveBooking(bookingId);
        LocalDateTime now = now();
        if (!"PUBLISHED".equals(task.status()) || now.isBefore(task.startsAt()) || now.isAfter(task.endsAt().plusMinutes(out ? 30 : 0))) {
            throw Problem.conflict("当前不在签到或签退窗口内，请联系管理员");
        }
        if (!out && b.checkedInAt() == null) {
            db.sql("UPDATE vol_service_booking SET checked_in_at=? WHERE id=?").params(now,bookingId).update();
        } else if (out && b.checkedInAt() != null && b.checkedOutAt() == null && !now.isBefore(b.checkedInAt())) {
            int minutes = Math.toIntExact(Duration.between(b.checkedInAt(),now.isAfter(task.endsAt()) ? task.endsAt() : now).toMinutes());
            db.sql("UPDATE vol_service_booking SET checked_out_at=?,minutes=? WHERE id=?").params(now,minutes,bookingId).update();
        } else {
            throw Problem.conflict("请按签到、签退顺序操作，每个动作只允许一次");
        }
        event(actor,out ? "CHECK_OUT" : "CHECK_IN","VOL_SERVICE_BOOKING",bookingId);
    }

    public void correct(long actor, long bookingId, Integer minutes, String reason) {
        lockActor(actor,false);
        Booking b = liveBooking(bookingId);
        Task task = task(b.taskId());
        b = liveBooking(bookingId);
        if (!now().isAfter(task.endsAt().plusMinutes(30))) throw Problem.conflict("签退窗口关闭后才可补录");
        if (minutes == null || minutes < 0 || minutes > Duration.between(task.startsAt(),task.endsAt()).toMinutes())
            throw Problem.invalid("工时须在0分钟与计划任务时长之间");
        db.sql("INSERT INTO vol_service_correction(booking_id,old_minutes,new_minutes,reason,operator_id) VALUES (?,?,?,?,?)")
            .params(bookingId,b.minutes(),minutes,Input.text(reason,1000,"修正原因"),actor).update();
        db.sql("UPDATE vol_service_booking SET minutes=? WHERE id=?").params(minutes,bookingId).update();
        event(actor,"CORRECT_SERVICE_MINUTES","VOL_SERVICE_BOOKING",bookingId);
    }

    public void evaluate(long actor, long id, String value) {
        lockActor(actor,false);
        Booking b = liveBooking(id);
        Task task = task(b.taskId());
        b = liveBooking(id);
        if (b.minutes() == null || !now().isAfter(task.endsAt())) throw Problem.conflict("完成服务后才可评价");
        db.sql("UPDATE vol_service_booking SET evaluation=?,evaluated_by=?,evaluated_at=? WHERE id=?")
            .params(Input.text(value,1000,"评价"),actor,now(),id).update();
        event(actor,"EVALUATE_SERVICE","VOL_SERVICE_BOOKING",id);
    }

    public Map<String,Object> history(Long user, Long task, int page, boolean self) {
        if (self) eligibility.requireVolunteer(user);
        String filter = user == null ? "b.task_id=:task" : "b.user_id=:user";
        var rows = db.sql("""
            SELECT b.id,b.task_id,u.nickname AS public_name,t.title,t.role_name,t.starts_at,t.ends_at,b.status,
                    b.checked_in_at,b.checked_out_at,b.minutes,b.evaluation,t.status AS task_status,:now AS server_time,
                   CASE WHEN b.status='BOOKED' AND b.minutes IS NULL AND :now>DATE_ADD(t.ends_at,INTERVAL 30 MINUTE)
                        THEN '缺少签到或签退' END AS anomaly
            FROM vol_service_booking b JOIN vol_service_task t ON t.id=b.task_id JOIN sys_user u ON u.id=b.user_id
            WHERE """+" "+filter+" ORDER BY t.starts_at DESC,b.id DESC LIMIT 51 OFFSET :offset")
            .param("task",task).param("user",user).param("now",now()).param("offset",offset(page)).query(V2Rows.MAP).list();
        if (user == null) return Map.of("items",rows);
        var total = db.sql("SELECT COUNT(minutes) AS completed,COALESCE(SUM(minutes),0) AS minutes FROM vol_service_booking WHERE user_id=? AND status='BOOKED'")
            .param(user).query(V2Rows.MAP).single();
        return Map.of("items",rows,"totals",total);
    }

    public List<Map<String,Object>> corrections(long booking) {
        return db.sql("""
            SELECT c.old_minutes,c.new_minutes,c.reason,c.corrected_at,u.nickname AS operator
            FROM vol_service_correction c JOIN sys_user u ON u.id=c.operator_id
            WHERE c.booking_id=? ORDER BY c.id DESC
            """).param(booking).query(V2Rows.MAP).list();
    }

    public Map<String,Object> certificate(long user, LocalDate from, LocalDate through) {
        lockActor(user,true);
        if (from == null || through == null || through.isBefore(from) || through.isAfter(LocalDate.now(clock)))
            throw Problem.invalid("请选择有效的服务期间");
        long minutes = db.sql("""
            SELECT COALESCE(SUM(b.minutes),0) FROM vol_service_booking b JOIN vol_service_task t ON t.id=b.task_id
            WHERE b.user_id=? AND b.status='BOOKED' AND t.starts_at>=? AND t.starts_at<?
            """).params(user,from,through.plusDays(1)).query(Long.class).single();
        if (minutes <= 0) throw Problem.conflict("期间内暂无有效工时");
        String id = UUID.randomUUID().toString();
        db.sql("""
            INSERT INTO vol_service_certificate(id,user_id,public_name,from_date,through_date,minutes,issued_at)
            SELECT ?,id,nickname,?,?,?,? FROM sys_user WHERE id=?
            """).params(id,from,through,minutes,now(),user).update();
        event(user,"ISSUE_SERVICE_CERTIFICATE","USER",user);
        return db.sql("SELECT id,public_name,from_date,through_date,minutes,issued_at FROM vol_service_certificate WHERE id=?")
            .param(id).query(V2Rows.MAP).single();
    }

    private void lockActor(long user, boolean volunteer) {
        if (Accounts.requireUser(users.lockUser(user)).status() != 1) throw Problem.forbidden("账号状态无效");
        if (volunteer) eligibility.requireVolunteer(user);
        else if (users.authorities(user).stream().noneMatch(row -> "ADMIN".equals(row.roleCode()))) throw Problem.forbidden("管理员权限无效");
    }

    private Task task(long id) {
        return db.sql("SELECT id,starts_at,ends_at,capacity,status FROM vol_service_task WHERE id=? FOR UPDATE")
            .param(id).query(Task.class).optional().orElseThrow(() -> Problem.missing("服务任务不存在"));
    }

    private Booking liveBooking(long id) {
        return db.sql("SELECT * FROM vol_service_booking WHERE id=? AND status='BOOKED'")
            .param(id).query(Booking.class).optional().orElseThrow(() -> Problem.missing("有效报名不存在"));
    }

    private int count(long task) {
        return db.sql("SELECT COUNT(*) FROM vol_service_booking WHERE task_id=? AND status='BOOKED'").param(task).query(Integer.class).single();
    }

    private int offset(int page) {
        if (page < 1 || page > 10000) throw Problem.invalid("页码无效");
        return (page-1)*50;
    }

    private LocalDateTime now() { return LocalDateTime.now(clock).truncatedTo(java.time.temporal.ChronoUnit.MILLIS); }

    private void event(long actor, String action, String entity, long id) { audit.success(actor,"VOLUNTEER",action,entity,id); }
}
