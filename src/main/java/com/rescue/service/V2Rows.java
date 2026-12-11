package com.rescue.service;

import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.RowMapper;

/** Preserve database business dates and wall-clock times when returning query projections. */
final class V2Rows {
    private V2Rows() {}

    static final RowMapper<Map<String,Object>> MAP=(result,row) -> {
        var fields=new LinkedHashMap<String,Object>();
        var schema=result.getMetaData();
        for (int i=1;i<=schema.getColumnCount();i++) {
            Object value=switch(schema.getColumnType(i)) {
                case Types.TIMESTAMP -> result.getObject(i,LocalDateTime.class);
                case Types.DATE -> result.getObject(i,LocalDate.class);
                default -> result.getObject(i);
            };
            fields.put(schema.getColumnLabel(i),value);
        }
        return fields;
    };
}
