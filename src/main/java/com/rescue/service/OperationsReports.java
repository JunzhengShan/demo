package com.rescue.service;

import com.rescue.common.Problem;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true)
public class OperationsReports {
    private final JdbcClient db;
    private final Clock clock;

    public OperationsReports(DataSource data,Clock inventoryClock) {
        db=JdbcClient.create(data);
        clock=inventoryClock;
    }

    public record Column(String key,String label) {}
    public record Report(String title,LocalDate from,LocalDate through,List<Column> columns,List<Map<String,Object>> rows) {}
    public record Definition(String title,List<Column> columns,String query) {}

    private static List<Column> columns(String... values) {
        return java.util.stream.IntStream.range(0,values.length/2)
            .mapToObj(i -> new Column(values[i*2],values[i*2+1])).toList();
    }

    private static final Map<String,Definition> REPORTS=Map.of(
        "rescue",new Definition("救助统计",columns("day","救助日期","dimension","动物种类","quantity","动物数量"),"""
            SELECT DATE(a.rescue_time) AS day,d.item_label AS dimension,COUNT(*) AS quantity
            FROM ani_animal a JOIN sys_dict_item d ON d.id=a.species_id
            WHERE a.rescue_time>=:from AND a.rescue_time<:until AND (:dimension IS NULL OR a.species_id=:dimension)
            GROUP BY DATE(a.rescue_time),d.id,d.item_label ORDER BY day,dimension
            """),
        "adoption",new Definition("领养转化",columns("day","救助日期","dimension","动物种类","rescued","救助动物数",
            "adopted","截至区间末曾领养动物数","rate","转化率（%）"),"""
            SELECT DATE(a.rescue_time) AS day,d.item_label AS dimension,COUNT(*) AS rescued,
                SUM(first_adoption.first_at IS NOT NULL) AS adopted,
                ROUND(100*SUM(first_adoption.first_at IS NOT NULL)/COUNT(*),2) AS rate
            FROM ani_animal a JOIN sys_dict_item d ON d.id=a.species_id
            LEFT JOIN (SELECT animal_id,MIN(adopted_at) first_at FROM adp_relation WHERE adopted_at<:until GROUP BY animal_id)
                first_adoption ON first_adoption.animal_id=a.id
            WHERE a.rescue_time>=:from AND a.rescue_time<:until AND (:dimension IS NULL OR a.species_id=:dimension)
            GROUP BY DATE(a.rescue_time),d.id,d.item_label ORDER BY day,dimension
            """),
        "consumption",new Definition("物资消耗",columns("day","出库日期","dimension","物资","category","分类","unit","单位",
            "quantity","正常领用数量"),"""
            SELECT DATE(g.created_at) AS day,m.material_name AS dimension,c.item_label AS category,u.item_label AS unit,
                SUM(-g.change_quantity) AS quantity
            FROM inv_stock_log g JOIN inv_outbound o ON o.id=g.outbound_id
            JOIN inv_material m ON m.id=g.material_id JOIN sys_dict_item u ON u.id=m.unit_id
            JOIN sys_dict_item c ON c.id=m.category_id
            WHERE g.business_type='OUTBOUND' AND o.outbound_type=1 AND g.created_at>=:from AND g.created_at<:until
              AND (:dimension IS NULL OR m.category_id=:dimension) AND (:material IS NULL OR m.id=:material)
            GROUP BY DATE(g.created_at),m.id,m.material_name,c.item_label,u.item_label ORDER BY day,dimension
            """),
        "donation",new Definition("捐赠汇总",columns("day","完成日期","kind","类型","dimension","物资","unit","单位",
            "records","笔数","amount","实际到账金额（元）","quantity","实际入库数量"),"""
            SELECT DATE(d.completed_at) AS day,CASE WHEN d.kind=1 THEN '善款' ELSE '物资' END AS kind,
                m.material_name AS dimension,u.item_label AS unit,COUNT(*) AS records,
                SUM(CASE WHEN d.kind=1 THEN d.actual_amount END) AS amount,
                SUM(CASE WHEN d.kind=2 THEN i.quantity END) AS quantity
            FROM donation d LEFT JOIN inv_inbound i ON i.donation_id=d.id AND i.status=1
            LEFT JOIN inv_material m ON m.id=i.material_id LEFT JOIN sys_dict_item u ON u.id=m.unit_id
            WHERE d.status=3 AND (d.kind=1 OR i.id IS NOT NULL) AND d.completed_at>=:from AND d.completed_at<:until
              AND (:dimension IS NULL OR d.kind=:dimension)
            GROUP BY DATE(d.completed_at),d.kind,m.id,m.material_name,u.item_label ORDER BY day,kind,dimension
            """),
        "volunteer",new Definition("志愿者工时",columns("day","服务日期","dimension","服务岗位",
            "records","已完成报名数","quantity","有效服务分钟"),"""
            SELECT DATE(t.starts_at) AS day,t.role_name AS dimension,COUNT(*) AS records,SUM(b.minutes) AS quantity
            FROM vol_service_booking b JOIN vol_service_task t ON t.id=b.task_id
            WHERE b.status='BOOKED' AND b.minutes IS NOT NULL AND t.starts_at>=:from AND t.starts_at<:until
              AND (:role IS NULL OR t.role_name=:role)
            GROUP BY DATE(t.starts_at),t.role_name ORDER BY day,dimension
            """)
    );

    public Report report(String key,LocalDate from,LocalDate through,Long dimension,Long material,String role) {
        Definition definition=REPORTS.get(key);
        if (definition==null) throw Problem.missing("报表类型不存在");
        LocalDate today=LocalDate.now(clock);
        LocalDate end=through==null ? today : through;
        LocalDate start=from==null ? end.withDayOfMonth(1) : from;
        if (end.isBefore(start) || ChronoUnit.DAYS.between(start,end)>366 || start.getYear()<1900 || end.getYear()>9998)
            throw Problem.invalid("日期范围无效，最多可查询367天");
        var rows=db.sql(definition.query()+" LIMIT 50001").param("from",start).param("until",end.plusDays(1))
            .param("dimension",dimension).param("material",material).param("role",role==null || role.isBlank() ? null : role)
            .query(V2Rows.MAP).list();
        if (rows.size()>50000) throw Problem.invalid("结果超过五万行，请缩短日期范围");
        return new Report(definition.title(),start,end,definition.columns(),rows);
    }

    public Map<String,Object> overview() {
        LocalDate today=LocalDate.now(clock);
        return db.sql("""
            SELECT a.rescued,a.in_care,a.monthly,a.treating,a.available,a.adopted_state,a.deceased,
                d.adopted,d.adoption_events,d.returns,ROUND(100*d.adopted/NULLIF(a.rescued,0),2) AS rate,
                (SELECT COUNT(*) FROM inv_material WHERE status=1) AS materials,
                (SELECT COUNT(*) FROM inv_material m WHERE m.status=1 AND m.safety_stock>
                    COALESCE((SELECT SUM(remaining_quantity) FROM inv_batch b WHERE b.material_id=m.id
                        AND (b.expiry_date IS NULL OR b.expiry_date>=:today)),0)) AS low_stock,
                (SELECT COALESCE(SUM(minutes),0) FROM vol_service_booking WHERE status='BOOKED') AS service_minutes,
                (SELECT COALESCE(SUM(actual_amount),0) FROM donation WHERE status=3 AND kind=1) AS funds
            FROM (SELECT COUNT(*) AS rescued,COALESCE(SUM(status IN (0,1)),0) AS in_care,
                    COALESCE(SUM(rescue_time>=:month AND rescue_time<:next),0) AS monthly,
                    COALESCE(SUM(status=0),0) AS treating,COALESCE(SUM(status=1),0) AS available,
                    COALESCE(SUM(status=2),0) AS adopted_state,COALESCE(SUM(status=3),0) AS deceased
                  FROM ani_animal) a
            CROSS JOIN (SELECT COUNT(DISTINCT animal_id) AS adopted,COUNT(*) AS adoption_events,
                    COALESCE(SUM(status=2),0) AS returns FROM adp_relation) d
            """).param("today",today).param("month",today.withDayOfMonth(1)).param("next",today.plusDays(1))
            .query(V2Rows.MAP).single();
    }

    public List<Map<String,Object>> adoptionTrend(LocalDate from,LocalDate through) {
        if (from==null || through==null || through.isBefore(from) || ChronoUnit.DAYS.between(from,through)>366)
            throw Problem.invalid("请选择有效的趋势日期范围");
        return db.sql("""
            SELECT DATE(adopted_at) AS day,COUNT(*) AS events,SUM(adopted_at=first_at AND id=first_id) AS first_adoptions
            FROM (SELECT id,adopted_at,
                    FIRST_VALUE(adopted_at) OVER chronology AS first_at,FIRST_VALUE(id) OVER chronology AS first_id
                  FROM adp_relation WINDOW chronology AS (PARTITION BY animal_id ORDER BY adopted_at,id)) history
            WHERE adopted_at>=? AND adopted_at<? GROUP BY DATE(adopted_at) ORDER BY day
            """).params(from,through.plusDays(1)).query(V2Rows.MAP).list();
    }
}
