package com.rescue.service;

import com.rescue.common.Problem;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public class BusinessReminders {
    private final JdbcClient db;
    private final Clock clock;

    public BusinessReminders(DataSource source,Clock inventoryClock) {
        db = JdbcClient.create(source);
        clock = inventoryClock;
    }

    private static final String LATEST_VACCINE = """
        FROM ani_medical m JOIN ani_animal a ON a.id=m.animal_id
        LEFT JOIN sys_dict_item vaccine ON vaccine.id=m.vaccine_type_id
        WHERE m.status=1 AND m.medical_type='VACCINE' AND a.status<>3 AND m.next_due_date IS NOT NULL
          AND NOT EXISTS (
            SELECT 1 FROM ani_medical newer
            WHERE newer.animal_id=m.animal_id AND newer.vaccine_type_id <=> m.vaccine_type_id
              AND newer.status=1 AND newer.medical_type='VACCINE'
              AND (newer.medical_time>m.medical_time OR (newer.medical_time=m.medical_time AND newer.id>m.id))
          )
        """;

    private static final String ACTIVE_FOLLOW = """
        FROM adp_followup f JOIN adp_relation r ON r.id=f.relation_id
        JOIN ani_animal a ON a.id=r.animal_id LEFT JOIN sys_user u ON u.id=f.volunteer_id
        WHERE r.status=1 AND f.status IN (0,1,2,4)
        """;

    public List<Map<String,Object>> vaccines(Long animal,boolean allDates,int page) {
        LocalDate today = LocalDate.now(clock);
        return db.sql("""
            SELECT m.id,m.animal_id,a.animal_name,m.medical_title,vaccine.item_label AS vaccine_name,
                   m.medical_time,m.next_due_date AS due_date,
                   CASE WHEN m.next_due_date<:today THEN 'OVERDUE' WHEN m.next_due_date=:today THEN 'DUE'
                        WHEN m.next_due_date<=:through THEN 'UPCOMING' ELSE 'PLANNED' END AS due_status
            """+LATEST_VACCINE+"""
              AND (:animal IS NULL OR m.animal_id=:animal)
              AND (:allDates OR m.next_due_date<=:through)
            ORDER BY m.next_due_date,m.id LIMIT 51 OFFSET :offset
            """).param("today",today).param("through",today.plusDays(30)).param("animal",animal)
            .param("allDates",allDates).param("offset",offset(page)).query(V2Rows.MAP).list();
    }

    public List<Map<String,Object>> follows(Long assignee,Integer status,String due,int page) {
        LocalDate today = LocalDate.now(clock);
        if (status != null && !List.of(0,1,2,4).contains(status)) throw Problem.invalid("未结回访状态无效");
        if (due != null && !List.of("OVERDUE","DUE","UPCOMING").contains(due)) throw Problem.invalid("到期状态无效");
        return db.sql("""
            SELECT f.id,r.id AS relation_id,a.animal_name,f.volunteer_id,u.nickname AS assignee,
                   f.planned_date AS due_date,f.status,
                   CASE WHEN f.planned_date<:today THEN 'OVERDUE' WHEN f.planned_date=:today THEN 'DUE'
                        ELSE 'UPCOMING' END AS due_status
            """+ACTIVE_FOLLOW+"""
              AND f.planned_date<=:through AND (:assignee IS NULL OR f.volunteer_id=:assignee)
              AND (:status IS NULL OR f.status=:status)
              AND (:due IS NULL OR CASE WHEN f.planned_date<:today THEN 'OVERDUE' WHEN f.planned_date=:today THEN 'DUE'
                   ELSE 'UPCOMING' END=:due)
            ORDER BY f.planned_date,f.id LIMIT 51 OFFSET :offset
            """).param("today",today).param("through",today.plusDays(7)).param("assignee",assignee)
            .param("status",status).param("due",due).param("offset",offset(page)).query(V2Rows.MAP).list();
    }

    public long vaccineCount() {
        return db.sql("SELECT COUNT(*) "+LATEST_VACCINE+" AND m.next_due_date<=?")
            .param(LocalDate.now(clock).plusDays(30)).query(Long.class).single();
    }

    public long followCount() {
        return db.sql("SELECT COUNT(*) "+ACTIVE_FOLLOW+" AND f.planned_date<=?")
            .param(LocalDate.now(clock).plusDays(7)).query(Long.class).single();
    }

    private int offset(int page) {
        if (page < 1 || page > 10000) throw Problem.invalid("页码无效");
        return (page-1)*50;
    }
}
