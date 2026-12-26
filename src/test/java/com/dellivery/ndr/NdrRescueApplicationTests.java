package com.dellivery.ndr;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Needs the database from docker-compose to be running. */
@SpringBootTest
class NdrRescueApplicationTests {
    @Autowired
    JdbcClient jdbc;

    @Test
    void migrationCreatesTables() {
        int count = jdbc.sql("""
                select count(*) from information_schema.tables
                where table_schema = 'public' and table_name in
                ('shipment','conversation','message','timeline_event','write_log','opt_out')
                """).query(Integer.class).single();
        assertEquals(6, count);
    }
}
