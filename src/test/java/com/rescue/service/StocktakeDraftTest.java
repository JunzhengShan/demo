package com.rescue.service;

import static org.junit.jupiter.api.Assertions.assertThrows;

import com.rescue.common.Problem;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import java.sql.Connection;
import org.springframework.jdbc.datasource.AbstractDataSource;
import org.junit.jupiter.api.Test;

class StocktakeDraftTest {
    private final AbstractDataSource data = new AbstractDataSource() {
        @Override public Connection getConnection() { throw new AssertionError("Invalid drafts must not reach the database"); }
        @Override public Connection getConnection(String user,String password) { return getConnection(); }
    };
    private final StocktakeService service = new StocktakeService(data,null,null,Clock.systemUTC(),null,30);

    @Test
    void rejectsMissingOrDuplicateBatchesBeforeAnyWrite() {
        var item = new StocktakeService.CountValue(1,BigDecimal.ZERO);
        assertThrows(Problem.class,() -> service.countAll(1,1,null));
        assertThrows(Problem.class,() -> service.countAll(1,1,List.of()));
        assertThrows(Problem.class,() -> service.countAll(1,1,Arrays.asList(item,null)));
        assertThrows(Problem.class,() -> service.countAll(1,1,List.of(item,item)));
    }

    @Test
    void rejectsAnInvalidLaterQuantityBeforeWritingTheFirstOne() {
        var valid = new StocktakeService.CountValue(1,new BigDecimal("1.234"));
        for (BigDecimal invalid : Arrays.asList(null,new BigDecimal("-1"),new BigDecimal("0.0001"),new BigDecimal("1000000000"))) {
            assertThrows(Problem.class,() -> service.countAll(1,1,List.of(valid,new StocktakeService.CountValue(2,invalid))));
        }
    }
}
